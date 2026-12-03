// WebAuthn helpers: passkeys = Face ID, fingerprint, Windows Hello.
const b64u = (buf) => btoa(String.fromCharCode(...new Uint8Array(buf))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
const fromB64u = (s) => Uint8Array.from(atob(s.replace(/-/g, '+').replace(/_/g, '/') + '==='.slice((s.length + 3) % 4)), (c) => c.charCodeAt(0));

export const passkeysSupported = () => typeof window !== 'undefined' && !!window.PublicKeyCredential && window.isSecureContext;

export async function platformAvailable() {
  try { return passkeysSupported() && await window.PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable(); } catch { return false; }
}

/** Create a passkey from server options (POST /api/me/passkeys/options). */
export async function createPasskey(o) {
  const cred = await navigator.credentials.create({
    publicKey: {
      challenge: fromB64u(o.challenge),
      rp: o.rp,
      user: { id: fromB64u(o.user.id), name: o.user.name, displayName: o.user.displayName },
      pubKeyCredParams: [{ type: 'public-key', alg: -7 }, { type: 'public-key', alg: -257 }],
      authenticatorSelection: { authenticatorAttachment: 'platform', userVerification: 'required', residentKey: 'preferred' },
      excludeCredentials: (o.excludeCredentials || []).map((id) => ({ type: 'public-key', id: fromB64u(id) })),
      attestation: 'none',
      timeout: 60000,
    },
  });
  return { clientDataJSON: b64u(cred.response.clientDataJSON), attestationObject: b64u(cred.response.attestationObject) };
}

/** Sign in with a passkey from server options (POST /api/auth/step/passkey-options). */
export async function usePasskey(o) {
  const cred = await navigator.credentials.get({
    publicKey: {
      challenge: fromB64u(o.challenge),
      rpId: o.rpId,
      allowCredentials: (o.allowCredentials || []).map((id) => ({ type: 'public-key', id: fromB64u(id) })),
      userVerification: 'required',
      timeout: 60000,
    },
  });
  return {
    id: cred.id,
    clientDataJSON: b64u(cred.response.clientDataJSON),
    authenticatorData: b64u(cred.response.authenticatorData),
    signature: b64u(cred.response.signature),
  };
}
