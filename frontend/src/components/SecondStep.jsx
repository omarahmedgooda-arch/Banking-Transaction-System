import { useState } from 'react';
import { Fingerprint, KeyRound, Mail, Send, Smartphone } from 'lucide-react';
import { post } from '../api';
import { useAuth } from '../auth';
import { passkeysSupported, usePasskey } from '../passkey';
import { onlyDigits } from '../format';
import { useL } from '../prefs';

/**
 * The second step after the password: confirm the e-mail (new account) or prove it's you on a new device
 * with an e-mail code, an authenticator-app code, or a passkey (Face ID / fingerprint / Windows Hello).
 */
export default function SecondStep({ step, onDone, onCancel }) {
  const L = useL();
  const { complete } = useAuth();
  const verifyEmail = step.purpose === 'VERIFY_EMAIL';
  const [method, setMethod] = useState(step.methods.includes('passkey') ? 'passkey' : step.methods.includes('telegram') ? 'telegram' : step.methods[0] || 'email');
  const [code, setCode] = useState('');
  const [remember, setRemember] = useState(true);
  const [error, setError] = useState('');
  const [info, setInfo] = useState(step.devCode ? `Test mode code: ${step.devCode}` : '');
  const [busy, setBusy] = useState(false);

  const finish = (res) => { const u = complete(res); onDone?.(u); };

  const submit = async (e) => {
    e?.preventDefault();
    if (!/^\d{6}$/.test(code)) { setError(L('Enter the 6 digits.', 'اكتب الـ 6 أرقام.')); return; }
    setBusy(true); setError('');
    try {
      finish(await post('/api/auth/step/verify', { challengeId: step.challengeId, method, code, remember: verifyEmail || remember }));
    } catch (err) { setError(err.message); setCode(''); } finally { setBusy(false); }
  };

  const passkey = async () => {
    setBusy(true); setError('');
    try {
      const o = await post('/api/auth/step/passkey-options', { challengeId: step.challengeId });
      const a = await usePasskey(o);
      finish(await post('/api/auth/step/passkey', { challengeId: step.challengeId, ...a, remember }));
    } catch (err) {
      setError(err.name === 'NotAllowedError' ? L('Cancelled. Try again or use a code.', 'اتلغت. جرّب تاني أو استخدم كود.') : err.message);
    } finally { setBusy(false); }
  };

  const resend = async () => {
    try {
      const r = await post('/api/auth/step/resend', { challengeId: step.challengeId });
      setInfo(r.devCode ? `Test mode code: ${r.devCode}` : L('We sent a new code.', 'بعتنالك كود جديد.'));
    } catch (err) { setError(err.message); }
  };

  const tabs = [
    step.methods.includes('passkey') && ['passkey', Fingerprint, L('Face / fingerprint', 'الوش / البصمة')],
    step.methods.includes('telegram') && ['telegram', Send, L('Telegram code', 'كود تليجرام')],
    step.methods.includes('email') && ['email', Mail, L('E-mail code', 'كود الإيميل')],
    step.methods.includes('totp') && ['totp', Smartphone, L('Authenticator', 'Authenticator')],
  ].filter(Boolean);

  return (
    <div className="stack-lg" data-testid="second-step">
      <div className="stack" style={{ alignItems: 'center', textAlign: 'center', gap: 8 }}>
        <div className="tx-icon" style={{ width: 64, height: 64, borderRadius: 20, background: 'var(--card)' }}><KeyRound size={28} color="var(--copper)" /></div>
        <h1 style={{ margin: 0 }}>{verifyEmail ? L('Confirm your e-mail', 'أكّد إيميلك') : L('New device', 'جهاز جديد')}</h1>
        <p className="small muted">{verifyEmail
          ? L('We sent a 6-digit code to', 'بعتنالك كود 6 أرقام على')
          : L("This device is new for your account. Prove it's you:", 'الجهاز ده جديد على حسابك. أكّد إنه إنت:')}</p>
        {(verifyEmail || method === 'email') && <p className="num" dir="ltr" style={{ fontWeight: 600 }}>{step.emailHint}</p>}
        {(verifyEmail || method === 'email') && <p className="tiny muted">{L("Can't find it? Check your Spam or Promotions folder.", 'مش لاقيه؟ بص في الـ Spam أو Promotions.')}</p>}
      </div>

      {tabs.length > 1 && (
        <div className="seg" role="tablist">
          {tabs.map(([k, Ic, label]) => (
            <button key={k} type="button" role="tab" aria-selected={method === k} className={method === k ? 'on' : ''} onClick={() => { setMethod(k); setError(''); setCode(''); }}>
              <Ic size={15} /> {label}
            </button>
          ))}
        </div>
      )}

      {error && <div role="alert" className="alert bad small">{error}</div>}
      {info && <div className="alert small" style={{ background: 'var(--card)' }}>{info}</div>}

      {method === 'passkey' ? (
        <button type="button" className="btn primary block" disabled={busy || !passkeysSupported()} onClick={passkey} data-testid="use-passkey">
          <Fingerprint size={18} /> {L('Use Face ID / fingerprint / Windows Hello', 'استخدم الوش أو البصمة أو Windows Hello')}
        </button>
      ) : (
        <form className="stack" onSubmit={submit}>
          <label htmlFor="step-code" className="label">{method === 'totp' ? L('Code from your authenticator app', 'الكود اللي في تطبيق Authenticator') : method === 'telegram' ? L('Code we sent you on Telegram', 'الكود اللي بعتناهولك على تليجرام') : L('Code from your e-mail', 'الكود اللي في الإيميل')}</label>
          <input id="step-code" className="input num" inputMode="numeric" autoComplete="one-time-code" dir="ltr"
            style={{ fontSize: 24, letterSpacing: 8, textAlign: 'center' }} value={code} onChange={(e) => setCode(onlyDigits(e.target.value, 6))} />
          <button className="btn primary block" disabled={busy}>{busy ? L('Checking…', 'بيتأكد…') : L('Confirm', 'تأكيد')}</button>
          {(method === 'email' || method === 'telegram') && <button type="button" className="link-btn small" onClick={resend}>{L("Didn't get it? Send again", 'موصلش؟ ابعت تاني')}</button>}
        </form>
      )}

      {!verifyEmail && (
        <label className="row small" style={{ gap: 8, cursor: 'pointer' }}>
          <input type="checkbox" checked={remember} onChange={(e) => setRemember(e.target.checked)} style={{ width: 18, height: 18 }} />
          {L("Remember this device (don't use on shared computers)", 'افتكر الجهاز ده (ماتعلّمش عليها في جهاز حد تاني)')}
        </label>
      )}
      {onCancel && <button type="button" className="btn ghost block" onClick={onCancel}>{L('Back', 'رجوع')}</button>}
    </div>
  );
}
