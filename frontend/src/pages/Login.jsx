import { useEffect, useState } from 'react';
import { get, post } from '../api';
import { Fingerprint } from 'lucide-react';
import { bioUser, forgetBio, platformAvailable, rememberBio, usePasskey } from '../passkey';
import { isNative } from '../native';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth';
import Icon from '../components/Icon';
import { Proverb } from '../components/ui';
import SecondStep from '../components/SecondStep';
import { time } from '../format';
import { useL } from '../prefs';

export default function Login() {
  const L = useL();
  const { login, complete, user, ready } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({ username: '', password: '' });
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const [showDemo, setShowDemo] = useState(false);
  const [demoLogin, setDemoLogin] = useState(false);
  const [step, setStep] = useState(null);
  useEffect(() => { get('/api/config').then((c) => setDemoLogin(!!c.demoLogin)).catch(() => {}); }, []);
  // This device logs in with Face ID / fingerprint: offer it first, and open it at once unless the person just logged out.
  const [bio, setBio] = useState(null); // the remembered username
  useEffect(() => {
    if (!ready || user) return;
    const who = bioUser();
    if (!who || isNative()) return;
    platformAvailable().then((ok) => {
      if (!ok) return;
      setBio(who);
      let skip = false;
      try { skip = sessionStorage.getItem('ershak.noAutoBio') === '1'; sessionStorage.removeItem('ershak.noAutoBio'); } catch { /* private mode */ }
      if (!skip) bioLogin(who, true);
    });
  }, [ready]); // eslint-disable-line react-hooks/exhaustive-deps

  const go = (u) => navigate(u.mustChangePassword ? '/change-password' : u.completeProfile ? '/complete-profile' : u.role === 'ADMIN' ? '/admin' : '/');
  const bioLogin = async (who, auto = false) => {
    setBusy(true);
    setError(null);
    try {
      const o = await post('/api/auth/passkey/start', { username: who });
      const a = await usePasskey(o);
      const res = await post('/api/auth/step/passkey', { challengeId: o.challengeId, ...a, remember: true });
      const u = complete(res);
      rememberBio(u.username);
      go(u);
    } catch (err) {
      if (err?.code === 'NO_PASSKEY') { forgetBio(); setBio(null); }
      // Closing the fingerprint window (or a browser that needs a tap first) is not an error worth showing.
      if (!(err?.name === 'NotAllowedError' || err?.name === 'AbortError') && !(auto && err?.code === 'NO_PASSKEY')) setError(err);
    } finally {
      setBusy(false);
    }
  };

  if (ready && user) return <Navigate to={user.role === 'ADMIN' ? '/admin' : '/'} replace />;

  const submit = async (e) => {
    e.preventDefault();
    if (!form.username.trim() || !form.password) {
      setError({ message: L('Enter your username and password.', 'اكتب اسم المستخدم والباسورد.') });
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const u = await login(form.username.trim(), form.password);
      if (u?.step) { setStep(u.step); return; }
      navigate(u.mustChangePassword ? '/change-password' : u.completeProfile ? '/complete-profile' : u.role === 'ADMIN' ? '/admin' : '/');
    } catch (err) {
      setError(err);
      setForm((f) => ({ ...f, password: '' }));
    } finally {
      setBusy(false);
    }
  };

  const locked = error?.code === 'USER_LOCKED';
  const byBank = locked && error.body?.byBank === true;

  if (step) {
    return <div className="auth"><SecondStep step={step} onDone={go} onCancel={() => { setStep(null); setForm((f) => ({ ...f, password: '' })); }} /></div>;
  }

  return (
    <div className="auth">
      <div className="brand" style={{ paddingTop: 12 }}>
        <img src={document.documentElement.dataset.theme === 'dark' ? '/ershak-logo2-dark.png' : '/ershak-logo2.png'} alt="قرشك Ershak" className="logo-img" style={{ marginBottom: 6 }} />
        <p className="small muted">صوت ضميرك في فلوسك · Your money’s conscience</p>
      </div>

      {error && (
        <div role="alert" className="alert bad">
          <Icon name="lock" color="var(--bad)" style={{ marginTop: 2 }} />
          <div className="stack" style={{ gap: 2 }}>
            {locked && !byBank && <Proverb lg style={{ textAlign: 'left' }}>التالتة تابتة</Proverb>}
            <p className="small" style={{ color: locked && !byBank ? 'var(--muted)' : 'var(--text)' }}>
              {byBank
                ? L('The bank has locked your login. Contact Ershak to get it opened.', 'البنك قفل الدخول لحسابك. كلّم قرشك علشان يفتحوه.')
                : locked
                ? L(`Too many wrong passwords. We locked your login to keep it safe. Try again at ${time(error.body.lockedUntil)}.`, `باسورد غلط كذا مرة، فقفلنا الدخول علشان أمانك. جرّب تاني الساعة ${time(error.body.lockedUntil)}.`)
                : error.message}
            </p>
          </div>
        </div>
      )}

      {bio && (
        <div className="stack" style={{ alignItems: 'center', gap: 10 }} data-testid="bio-login">
          <button type="button" className="btn primary block" disabled={busy} onClick={() => bioLogin(bio)} style={{ gap: 10 }}>
            <Fingerprint size={22} /> {L(`Log in with fingerprint · ${bio}`, `ادخل بالبصمة · ${bio}`)}
          </button>
          <button type="button" className="btn ghost sm" onClick={() => { forgetBio(); setBio(null); }}>{L('Use another account', 'ادخل بحساب تاني')}</button>
          <p className="tiny muted">{L('or with your password', 'أو بالباسورد')}</p>
        </div>
      )}

      <form className="stack-lg" onSubmit={submit} noValidate>
        <div className="field">
          <label htmlFor="username">{L('Username', 'اسم المستخدم')}</label>
          <input id="username" className="input" autoComplete="username" autoCapitalize="none" spellCheck={false}
            value={form.username} onChange={(e) => setForm({ ...form, username: e.target.value })} />
        </div>
        <div className="field">
          <label htmlFor="password">{L('Password', 'الباسورد')}</label>
          <input id="password" type="password" className="input" autoComplete="current-password"
            value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} />
        </div>
        <button className="btn primary block" disabled={busy}>{busy ? L('Logging in…', 'بيدخل…') : L('Log in', 'دخول')}</button>
      </form>

      <div className="spacer" />

      <div className="stack" style={{ alignItems: 'center', gap: 14 }}>
        <p className="small muted">{L('New here?', 'أول مرة؟')} <Link to="/register" style={{ fontWeight: 600 }}>{L('Open an account', 'اعمل حساب')}</Link></p>
        <p className="row tiny muted" style={{ gap: 6 }}>
          <Icon name="shield" size={14} /> {L('Your password is stored safely and no one can read it, not even us.', 'الباسورد محفوظ بأمان ومحدش يقدر يقراه، حتى احنا.')}
        </p>
      </div>
    </div>
  );
}
