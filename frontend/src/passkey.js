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

// ----- "this device logs in with Face ID / fingerprint"
// Remembers which user has a passkey on this device, so the login page can offer it first
// and the app knows when to ask for it.
const BIO_KEY = 'ershein.bioUser';
const ASKED_KEY = 'ershein.bioAsked.';
const ls = {
  get: (k) => { try { return localStorage.getItem(k); } catch { return null; } },
  set: (k, v) => { try { localStorage.setItem(k, v); } catch { /* private mode */ } },
  del: (k) => { try { localStorage.removeItem(k); } catch { /* private mode */ } },
};
export const bioUser = () => ls.get(BIO_KEY);
export const rememberBio = (username) => ls.set(BIO_KEY, String(username).toLowerCase());
export const forgetBio = () => ls.del(BIO_KEY);
/** "Later" hides the question on this device for 3 days. */
export const bioAskedRecently = (username) => Date.now() - Number(ls.get(ASKED_KEY + String(username).toLowerCase()) || 0) < 3 * 86_400_000;
export const bioAskLater = (username) => ls.set(ASKED_KEY + String(username).toLowerCase(), String(Date.now()));

/** Adds this device's Face ID / fingerprint to the logged-in user. "Already added" counts as done. */
export async function addDevicePasskey(post, username) {
  const o = await post('/api/me/passkeys/options');
  let c;
  try {
    c = await createPasskey(o);
  } catch (e) {
    if (e?.name === 'InvalidStateError') { rememberBio(username); return 'exists'; } // this device already has one
    throw e;
  }
  const ua = navigator.userAgent;
  const label = /iPhone|iPad/.test(ua) ? 'Face ID / Touch ID' : /Android/.test(ua) ? 'Android fingerprint' : /Windows/.test(ua) ? 'Windows Hello' : /Mac/.test(ua) ? 'Touch ID' : 'Passkey';
  await post('/api/me/passkeys', { ...c, label });
  rememberBio(username);
  return 'added';
}
