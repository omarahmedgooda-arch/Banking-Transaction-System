import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { post , get } from '../api';
import { useAuth } from '../auth';
import Icon from '../components/Icon';
import SecondStep from '../components/SecondStep';
import { Proverb } from '../components/ui';
import { useL } from '../prefs';

const rules = [
  { test: (p) => p.length >= 8, label: '8+ characters', ar: '8 حروف أو أكتر' },
  { test: (p) => /[A-Z]/.test(p), label: 'Upper case', ar: 'حرف كابيتال' },
  { test: (p) => /[a-z]/.test(p), label: 'Lower case', ar: 'حرف سمول' },
  { test: (p) => /\d/.test(p), label: 'A number', ar: 'رقم' },
];

export default function Register() {
  const L = useL();
  const { login } = useAuth();
  const [step, setStep] = useState(null);
  const [siteKey, setSiteKey] = useState('');
  const [captcha, setCaptcha] = useState('');
  const [hp, setHp] = useState('');
  const navigate = useNavigate();
  const [form, setForm] = useState({ fullName: '', email: '', phone: '', username: '', password: '' });
  const [errors, setErrors] = useState({});
  const [serverError, setServerError] = useState('');
  const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  const validate = () => {
    const e = {};
    if (!form.fullName.trim()) e.fullName = L('Enter your full name.', 'اكتب اسمك بالكامل.');
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(form.email)) e.email = L('Enter a valid email.', 'اكتب إيميل صحيح.');
    if (!/^01[0125]\d{8}$/.test(form.phone.replace(/\s/g, ''))) e.phone = L('Use an Egyptian mobile like 01012345678.', 'اكتب رقم موبايل مصري زي 01012345678.');
    if (!/^[a-zA-Z0-9._]{3,30}$/.test(form.username)) e.username = L('3-30 letters, numbers, dots or underscores.', 'من 3 لـ 30 حرف أو رقم أو نقطة أو _');
    if (!rules.every((r) => r.test(form.password))) e.password = L('Your password needs all four checks.', 'الباسورد لازم يحقق الأربع شروط.');
    setErrors(e);
    return Object.keys(e).length === 0;
  };

  const submit = async (e) => {
    e.preventDefault();
    if (!validate()) return;
    setBusy(true);
    setServerError('');
    try {
      if (siteKey && !captcha) { setServerError(L("Please confirm you're not a robot.", 'أكّد إنك مش روبوت الأول.')); return; }
      const res = await post('/api/auth/register', { ...form, phone: form.phone.replace(/\s/g, ''), website: hp, captcha });
      if (res.step) { setStep(res.step); return; }
      const u = await login(form.username, form.password);
      if (u?.step) { setStep(u.step); return; }
      navigate('/profile?open=1');
    } catch (err) {
      setServerError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const field = (key, label, props = {}) => (
    <div className="field">
      <label htmlFor={key}>{label}</label>
      <input id={key} className={`input${errors[key] ? ' invalid' : ''}`} value={form[key]} onChange={set(key)} {...props} />
      {errors[key] && <p className="error-text">{errors[key]}</p>}
    </div>
  );

  // Cloudflare Turnstile ("are you a person?") when the server has keys.
  useEffect(() => { get('/api/config').then((c) => setSiteKey(c.captchaSiteKey || '')).catch(() => {}); }, []);
  useEffect(() => {
    if (!siteKey) return;
    // Explicit render, so the box also appears when the page is opened again without a reload.
    const draw = () => {
      const box = document.getElementById('captcha-box');
      if (box && window.turnstile && !box.hasChildNodes()) {
        window.turnstile.render(box, { sitekey: siteKey, callback: (t) => setCaptcha(t), 'expired-callback': () => setCaptcha('') });
      }
    };
    if (window.turnstile) { draw(); return; }
    window.onTurnstileLoad = draw;
    if (!document.getElementById('cf-turnstile')) {
      const sc = document.createElement('script');
      sc.id = 'cf-turnstile'; sc.src = 'https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit&onload=onTurnstileLoad'; sc.async = true;
      document.head.appendChild(sc);
    }
  }, [siteKey]);

  if (step) {
    return <div className="auth"><SecondStep step={step} onDone={() => navigate('/profile?open=1')} /></div>;
  }

  return (
    <div className="auth">
      <div className="topbar">
        <Link to="/login" className="icon-btn" aria-label="Back"><Icon name="back" style={{ transform: L('none', 'scaleX(-1)') }} /></Link>
        <img src="/ershak-coin2.png" alt="" width="36" height="36" className="coin" style={{ width: 36, height: 36 }} />
      </div>
      <div className="stack" style={{ gap: 6 }}>
        <h1>{L('Open your Ershak account', 'اعمل حسابك في قرشك')}</h1>
        <p className="small muted">{L('Takes a minute. No fees, no interest.', 'دقيقة واحدة. من غير رسوم ولا فوايد.')}</p>
      </div>
      {serverError && <div role="alert" className="alert bad small">{serverError}</div>}
      <form className="stack-lg" onSubmit={submit} noValidate>
        {field('fullName', L('Full name', 'الاسم بالكامل'), { autoComplete: 'name', placeholder: 'Omar Ahmed' })}
        {field('email', L('Email', 'الإيميل'), { type: 'email', autoComplete: 'email', placeholder: 'name@example.com' })}
        {field('phone', L('Mobile number', 'رقم الموبايل'), { inputMode: 'tel', autoComplete: 'tel', placeholder: '01012345678' })}
        {field('username', L('Username', 'اسم المستخدم'), { autoCapitalize: 'none', autoComplete: 'username', placeholder: 'your.name' })}
        <div className="field">
          <label htmlFor="password">{L('Password', 'الباسورد')}</label>
          <input id="password" type="password" className={`input${errors.password ? ' invalid' : ''}`}
            autoComplete="new-password" value={form.password} onChange={set('password')} />
          <div className="chips">
            {rules.map((r) => (
              <span key={r.label} className={`badge ${r.test(form.password) ? 'ok' : ''}`}>
                {r.test(form.password) && <Icon name="check" size={12} stroke={2.4} />} {L(r.label, r.ar)}
              </span>
            ))}
          </div>
          {errors.password && <p className="error-text">{errors.password}</p>}
        </div>
        <input type="text" name="website" tabIndex={-1} autoComplete="off" value={hp} onChange={(e) => setHp(e.target.value)}
          aria-hidden="true" style={{ position: 'absolute', left: '-9999px', width: 1, height: 1, opacity: 0 }} />
        {siteKey && <div id="captcha-box" style={{ alignSelf: 'center', minHeight: 65 }} />}
        <button className="btn primary block" disabled={busy}>{busy ? L('Creating…', 'بنعمل الحساب…') : L('Create account', 'اعمل الحساب')}</button>
      </form>
    </div>
  );
}
