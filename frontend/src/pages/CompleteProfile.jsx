import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Mail, Phone, ShieldCheck } from 'lucide-react';
import { post } from '../api';
import { useAuth } from '../auth';
import { onlyDigits } from '../format';
import { useL } from '../prefs';

const DEVICE_KEY = 'ershein.device';

/** First login on a ready-made account: the person types their own e-mail and phone, then the code sent to that e-mail. */
export default function CompleteProfile() {
  const L = useL();
  const { user, refresh, logout } = useAuth();
  const navigate = useNavigate();
  const [f, setF] = useState({ email: '', phone: '' });
  const [step, setStep] = useState(null); // { emailHint, devCode? }
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const finish = async (deviceToken) => {
    if (deviceToken) { try { localStorage.setItem(DEVICE_KEY, deviceToken); } catch { /* private mode */ } }
    await refresh();
    navigate(user?.role === 'ADMIN' ? '/admin' : '/', { replace: true });
  };
  const send = async (e) => {
    e.preventDefault();
    setBusy(true); setError('');
    try {
      const r = await post('/api/me/claim', f);
      if (r.done) {
        const d = await post('/api/me/claim/direct');
        await finish(d.deviceToken);
      } else setStep(r);
    } catch (err) { setError(err.message); } finally { setBusy(false); }
  };
  const verify = async (e) => {
    e.preventDefault();
    setBusy(true); setError('');
    try {
      const r = await post('/api/me/claim/verify', { code });
      await finish(r.deviceToken);
    } catch (err) { setError(err.message); } finally { setBusy(false); }
  };

  return (
    <div className="auth">
      <div className="stack" style={{ width: '100%', gap: 16 }}>
        <img src={document.documentElement.dataset.theme === 'dark' ? '/ershein-logo-dark.png' : '/ershein-logo.png'} alt="قِرشين Ershein" className="logo-img" style={{ alignSelf: 'center' }} />
        <section className="card stack" data-testid="complete-profile">
          <div className="row" style={{ gap: 8 }}><ShieldCheck size={22} color="var(--copper)" /><h1 style={{ margin: 0 }}>{L(`Welcome, ${user?.fullName || ''}`, `أهلًا ${user?.fullName || ''}`)}</h1></div>
          <p className="small muted">{L('This account is ready with a few months of activity. Add your own e-mail and phone so codes and alerts reach you.',
            'الحساب ده جاهز وفيه بيانات كام شهر. حط إيميلك ورقمك علشان الأكواد والتنبيهات توصلك إنت.')}</p>
          {!step ? (
            <form className="stack" onSubmit={send}>
              <div className="field"><label htmlFor="cp-email">{L('E-mail', 'الإيميل')}</label>
                <div className="input-icon"><Mail size={18} /><input id="cp-email" className="input" type="email" dir="ltr" autoComplete="email" required value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} /></div></div>
              <div className="field"><label htmlFor="cp-phone">{L('Mobile number', 'رقم الموبايل')}</label>
                <div className="input-icon"><Phone size={18} /><input id="cp-phone" className="input num" type="tel" dir="ltr" inputMode="tel" autoComplete="tel" placeholder="01xxxxxxxxx" required value={f.phone} onChange={(e) => setF({ ...f, phone: e.target.value.replace(/[^\d+]/g, '') })} /></div></div>
              {error && <p className="error-text" role="alert">{error}</p>}
              <button type="submit" className="btn primary block" disabled={busy}>{L('Continue', 'كمّل')}</button>
            </form>
          ) : (
            <form className="stack" onSubmit={verify}>
              <p className="small">{L(`We sent a 6-digit code to ${step.emailHint}.`, `بعتنالك كود 6 أرقام على ${step.emailHint}.`)}</p>
              <p className="tiny muted">{L('This code confirms your e-mail. Your phone number is confirmed on Telegram from your profile.', 'الكود ده بيأكد الإيميل. رقم الموبايل بتأكّده على تليجرام من صفحة البروفايل.')}</p>
              <input className="input num" dir="ltr" inputMode="numeric" autoComplete="one-time-code" autoFocus placeholder="••••••" aria-label={L('Code', 'الكود')} value={code} onChange={(e) => setCode(onlyDigits(e.target.value, 6))} />
              <p className="tiny muted">{L("Can't find it? Check your Spam or Promotions folder.", 'مش لاقيه؟ بص في الـ Spam أو Promotions.')}</p>
              {step.devCode && <p className="tiny muted">Test mode: {step.devCode}</p>}
              {error && <p className="error-text" role="alert">{error}</p>}
              <button type="submit" className="btn primary block" disabled={busy || code.length !== 6}>{L('Confirm', 'تأكيد')}</button>
              <button type="button" className="btn ghost sm" onClick={() => { setStep(null); setCode(''); }}>{L('Change e-mail or phone', 'غيّر الإيميل أو الرقم')}</button>
            </form>
          )}
        </section>
        <button type="button" className="btn ghost sm" onClick={logout}>{L('Log out', 'خروج')}</button>
      </div>
    </div>
  );
}
