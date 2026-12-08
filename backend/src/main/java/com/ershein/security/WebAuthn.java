package com.ershein.security;

import com.ershein.exception.ValidationException;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Passkeys (WebAuthn level 2) on the JDK only: Face ID, fingerprint, Windows Hello.
 * Registration uses "none" attestation, so we only need the credential's public key from authData.
 * Supports ES256 (most phones) and RS256 (Windows Hello).
 */
public final class WebAuthn {

    private WebAuthn() {
    }

    public record Credential(String credentialId, byte[] cosePublicKey, long signCount) {
    }

    private static final Base64.Decoder B64 = Base64.getUrlDecoder();

    public static byte[] b64(String s) {
        return B64.decode(s.replace('+', '-').replace('/', '_').replace("=", ""));
    }

    public static String b64(byte[] b) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    /** Checks clientDataJSON: type, challenge and origin. */
    private static void checkClientData(byte[] clientDataJSON, String type, String challenge, String origin) {
        String cd = new String(clientDataJSON, StandardCharsets.UTF_8);
        if (!cd.contains("\"type\":\"" + type + "\"")) {
            throw new ValidationException("PASSKEY_FAILED", "Passkey check failed (type).");
        }
        if (!cd.contains("\"challenge\":\"" + challenge + "\"")) {
            throw new ValidationException("PASSKEY_FAILED", "Passkey check failed (challenge).");
        }
        if (!cd.contains("\"origin\":\"" + origin + "\"")) {
            throw new ValidationException("PASSKEY_FAILED", "Passkey check failed (origin).");
        }
    }

    private static void checkRp(byte[] authData, String rpId) throws Exception {
        byte[] rpHash = MessageDigest.getInstance("SHA-256").digest(rpId.getBytes(StandardCharsets.UTF_8));
        if (!Arrays.equals(Arrays.copyOfRange(authData, 0, 32), rpHash)) {
            throw new ValidationException("PASSKEY_FAILED", "Passkey check failed (site).");
        }
        if ((authData[32] & 0x01) == 0) {
            throw new ValidationException("PASSKEY_FAILED", "Passkey check failed (user not present).");
        }
    }

    /** Verifies navigator.credentials.create() output and returns the new credential. */
    public static Credential register(String clientDataB64, String attestationB64, String challenge, String origin,
                                      String rpId) {
        try {
            byte[] clientData = b64(clientDataB64);
            checkClientData(clientData, "webauthn.create", challenge, origin);
            Object att = new Cbor(b64(attestationB64)).read();
            if (!(att instanceof Map<?, ?> m) || !(m.get("authData") instanceof byte[] authData)) {
                throw new ValidationException("PASSKEY_FAILED", "Passkey check failed (format).");
            }
            checkRp(authData, rpId);
            if ((authData[32] & 0x40) == 0) {
                throw new ValidationException("PASSKEY_FAILED", "Passkey check failed (no key).");
            }
            long count = ByteBuffer.wrap(authData, 33, 4).getInt() & 0xffffffffL;
            int pos = 37 + 16; // aaguid
            int idLen = ((authData[pos] & 0xff) << 8) | (authData[pos + 1] & 0xff);
            pos += 2;
            byte[] credId = Arrays.copyOfRange(authData, pos, pos + idLen);
            pos += idLen;
            Cbor keyReader = new Cbor(authData, pos);
            keyReader.read();
            byte[] cose = Arrays.copyOfRange(authData, pos, keyReader.pos);
            publicKey(cose); // must parse
            return new Credential(b64(credId), cose, count);
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            throw new ValidationException("PASSKEY_FAILED", "Passkey check failed.");
        }
    }

    /** Verifies navigator.credentials.get() output; returns the new sign count. */
    public static long verify(byte[] cose, long storedCount, String clientDataB64, String authDataB64, String signatureB64,
                              String challenge, String origin, String rpId) {
        try {
            byte[] clientData = b64(clientDataB64);
            checkClientData(clientData, "webauthn.get", challenge, origin);
            byte[] authData = b64(authDataB64);
            checkRp(authData, rpId);
            long count = ByteBuffer.wrap(authData, 33, 4).getInt() & 0xffffffffL;
            if (count != 0 && count <= storedCount) {
                throw new ValidationException("PASSKEY_FAILED", "This passkey looks cloned. Use another way to log in.");
            }
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(clientData);
            ByteArrayOutputStream signed = new ByteArrayOutputStream();
            signed.write(authData);
            signed.write(hash);
            Object[] key = publicKey(cose);
            Signature sig = Signature.getInstance((String) key[1]);
            sig.initVerify((PublicKey) key[0]);
            sig.update(signed.toByteArray());
            if (!sig.verify(b64(signatureB64))) {
                throw new ValidationException("PASSKEY_FAILED", "Passkey check failed (signature).");
            }
            return count;
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            throw new ValidationException("PASSKEY_FAILED", "Passkey check failed.");
        }
    }

    /** COSE key -> [PublicKey, JCA signature name]. */
    private static Object[] publicKey(byte[] cose) throws Exception {
        Object o = new Cbor(cose).read();
        if (!(o instanceof Map<?, ?> m)) {
            throw new IllegalArgumentException("bad key");
        }
        long kty = ((Number) m.get(1L)).longValue();
        if (kty == 2) {
            byte[] x = (byte[]) m.get(-2L);
            byte[] y = (byte[]) m.get(-3L);
            AlgorithmParameters p = AlgorithmParameters.getInstance("EC");
            p.init(new ECGenParameterSpec("secp256r1"));
            ECParameterSpec spec = p.getParameterSpec(ECParameterSpec.class);
            PublicKey k = KeyFactory.getInstance("EC").generatePublic(
                    new ECPublicKeySpec(new ECPoint(new BigInteger(1, x), new BigInteger(1, y)), spec));
            return new Object[] {k, "SHA256withECDSA"};
        }
        if (kty == 3) {
            byte[] n = (byte[]) m.get(-1L);
            byte[] e = (byte[]) m.get(-2L);
            PublicKey k = KeyFactory.getInstance("RSA").generatePublic(
                    new RSAPublicKeySpec(new BigInteger(1, n), new BigInteger(1, e)));
            return new Object[] {k, "SHA256withRSA"};
        }
        throw new IllegalArgumentException("unsupported key type " + kty);
    }

    /** Just enough CBOR (RFC 8949) for WebAuthn: ints, bytes, text, arrays, maps, simple values. */
    static final class Cbor {
        private final byte[] b;
        int pos;

        Cbor(byte[] b) {
            this(b, 0);
        }

        Cbor(byte[] b, int pos) {
            this.b = b;
            this.pos = pos;
        }

        Object read() {
            int ib = b[pos++] & 0xff;
            int major = ib >> 5;
            int info = ib & 0x1f;
            long len = info < 24 ? info : switch (info) {
                case 24 -> b[pos++] & 0xffL;
                case 25 -> { long v = ((b[pos] & 0xffL) << 8) | (b[pos + 1] & 0xffL); pos += 2; yield v; }
                case 26 -> { long v = ByteBuffer.wrap(b, pos, 4).getInt() & 0xffffffffL; pos += 4; yield v; }
                case 27 -> { long v = ByteBuffer.wrap(b, pos, 8).getLong(); pos += 8; yield v; }
                default -> throw new IllegalArgumentException("indefinite CBOR not supported");
            };
            switch (major) {
                case 0: return len;
                case 1: return -1 - len;
                case 2: { byte[] out = Arrays.copyOfRange(b, pos, pos + (int) len); pos += (int) len; return out; }
                case 3: { String out = new String(b, pos, (int) len, StandardCharsets.UTF_8); pos += (int) len; return out; }
                case 4: { List<Object> l = new ArrayList<>(); for (long i = 0; i < len; i++) l.add(read()); return l; }
                case 5: { Map<Object, Object> m = new LinkedHashMap<>(); for (long i = 0; i < len; i++) m.put(read(), read()); return m; }
                case 6: return read(); // tag: ignore
                default: return info == 20 ? Boolean.FALSE : info == 21 ? Boolean.TRUE : null;
            }
        }
    }
}
