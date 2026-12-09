package com.ershein.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.SecureRandom;

/** Authenticator-app codes (RFC 6238, 30 s, 6 digits, SHA-1) — works with Google/Microsoft Authenticator. */
public final class Totp {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final SecureRandom RANDOM = new SecureRandom();

    private Totp() {
    }

    public static String newSecret() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 32; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(32)));
        }
        return sb.toString();
    }

    /** "١٢٣ ٤٥٦" -> "123456": Arabic or Persian digits from a phone keyboard, spaces from a copied code. */
    public static String asciiDigits(String code) {
        if (code == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (char ch : code.toCharArray()) {
            if (ch >= '\u0660' && ch <= '\u0669') {
                sb.append((char) ('0' + ch - '\u0660'));
            } else if (ch >= '\u06F0' && ch <= '\u06F9') {
                sb.append((char) ('0' + ch - '\u06F0'));
            } else if (!Character.isWhitespace(ch)) {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    public static String uri(String secret, String account) {
        return "otpauth://totp/Ershein:" + account + "?secret=" + secret + "&issuer=Ershein&digits=6&period=30";
    }

    /** Accepts the current code and one step either side (clock drift). */
    public static boolean verify(String secret, String code, long nowMillis) {
        code = asciiDigits(code);
        if (code == null || !code.trim().matches("\\d{6}")) {
            return false;
        }
        long step = nowMillis / 30_000L;
        for (long s = step - 1; s <= step + 1; s++) {
            if (code(secret, s).equals(code.trim())) {
                return true;
            }
        }
        return false;
    }

    static String code(String secret, long step) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(base32(secret), "HmacSHA1"));
            byte[] h = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
            int o = h[h.length - 1] & 0xf;
            int bin = ((h[o] & 0x7f) << 24) | ((h[o + 1] & 0xff) << 16) | ((h[o + 2] & 0xff) << 8) | (h[o + 3] & 0xff);
            return String.format("%06d", bin % 1_000_000);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] base32(String s) {
        String in = s.replace("=", "").toUpperCase();
        ByteBuffer out = ByteBuffer.allocate(in.length() * 5 / 8);
        int buffer = 0;
        int bits = 0;
        for (char c : in.toCharArray()) {
            buffer = (buffer << 5) | ALPHABET.indexOf(c);
            bits += 5;
            if (bits >= 8) {
                out.put((byte) (buffer >> (bits - 8)));
                bits -= 8;
            }
        }
        return out.array();
    }
}
