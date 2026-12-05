import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { get, post } from '../api';
import { useAuth } from '../auth';
import Icon from '../components/Icon';
import SetPin from '../components/SetPin';
import { useToast } from '../components/Toast';
import { AmountInput, ErrorCard, Proverb, Sheet, Skeleton, useLoader } from '../components/ui';
import { dateTime, egp, typeLabel } from '../format';
import { play, setSoundOn, soundOn } from '../sound';
import { useL } from '../prefs';
import { Hidden } from '../components/Balance';

export default function Profile() {
  const L = useL();
  const { user, logout } = useAuth();
  const toast = useToast();
  const [params, setParams] = useSearchParams();
  const accounts = useLoader(() => get('/api/accounts'));
  const pin = useLoader(() => get('/api/me/pin'));
  const tg = useLoader(() => get('/api/me/telegram'));
  const phonePending = tg.data?.phoneCheck === true;
  const [pinSheet, setPinSheet] = useState(params.get('pin') === '1');
  const [opening, setOpening] = useState(params.get('open') === '1');
  const [sound, setSound] = useState(soundOn());

  const toggleSound = () => {
    const next = !sound;
    setSound(next);
    setSoundOn(next);
    if (next) play('received', { force: true });
  };

  useEffect(() => {
    if (params.get('open')) setParams({}, { replace: true });
  }, [params, setParams]);

  const copy = async (text) => {
    try {
      await navigator.clipboard.writeText(text);
      toast(L('Account number copied.', 'رقم الحساب اتنسخ.'));
    } catch {
      toast(text);
    }
  };

  return (
    <main className="page">
      <div className="row">
        <div className="tx-icon" style={{ width: 56, height: 56, borderRadius: '50%', background: 'var(--line)', fontWeight: 600, fontSize: 18 }}>
          {user?.fullName?.split(' ').map((p) => p[0]).slice(0, 2).join('')}
        </div>
        <div>
          <h1 style={{ fontSize: 20 }}>{user?.fullName}</h1>
          <p className="small muted">@{user?.username}</p>
        </div>
      </div>

      {phonePending && <PhoneCheck onVerified={() => { tg.reload(); setOpening(true); }} />}

      <div className="between">
        <h2>{L('Your accounts', 'حساباتك')}</h2>
        <button type="button" className="btn sm primary" onClick={() => setOpening(true)}><Icon name="plus" size={16} stroke={2.2} /> {L('Open account', 'افتح حساب')}</button>
      </div>
      {accounts.loading && <Skeleton height={120} />}
      {accounts.error && <ErrorCard error={accounts.error} onRetry={accounts.reload} />}
      {accounts.data?.map((a) => (
        <div key={a.id} className="card stack" style={{ gap: 10 }}>
          <div className="between">
            <h3>{typeLabel[a.type]}</h3>
            <span className={`badge ${a.status === 'ACTIVE' ? 'ok' : 'bad'}`}>{a.status === 'ACTIVE' ? L('Active', 'شغال') : L('Frozen', 'مجمّد')}</span>
          </div>
          <button type="button" className="between inset" style={{ border: 0, color: 'var(--text)', cursor: 'pointer', width: '100%' }} onClick={() => copy(a.accountNumber)}>
            <span className="num" style={{ letterSpacing: '0.06em' }}>{a.accountNumber.replace(/(\d{4})(?=\d)/g, '$1 ')}</span>
            <Icon name="copy" size={16} color="var(--muted)" />
          </button>
          <div className="between small"><span className="muted">{L('Balance', 'الرصيد')}</span><Hidden className="num" value={a.balance} format={egp} /></div>
          <p className="tiny muted">
            {a.type === 'SAVINGS' ? L('No interest · 30 withdrawals or transfers a month', 'من غير فوايد · 30 سحب أو تحويل في الشهر') : L(`Overdraft up to ${egp(a.overdraftLimit)} · no monthly limit`, `سحب على المكشوف لحد ${egp(a.overdraftLimit)} · من غير حد شهري`)}
          </p>
        </div>
      ))}

      <div className="card list">
        <button type="button" className="tx" style={{ width: '100%', background: 'none', border: 0, cursor: 'pointer', fontSize: 15, color: 'var(--text)' }} onClick={() => setPinSheet(true)} data-testid="pin-row">
          <div className="tx-icon"><Icon name="lock" size={18} /></div>
          <span className="tx-main" style={{ textAlign: 'start' }}>{L('Transfer PIN', 'الرقم السري للتحويل')}</span>
          <span className={`badge ${pin.data?.set ? 'ok' : 'warn'}`}>{pin.data?.set ? L('Set', 'متعمل') : L('Not set', 'مش متعمل')}</span>
        </button>
        <Link to="/security" className="tx"><div className="tx-icon"><Icon name="shield" size={18} /></div><span className="tx-main">{L('Login security (Face ID, fingerprint, devices)', 'أمان الدخول (البصمة، الوش، الأجهزة)')}</span><Icon name="chevron" size={18} color="var(--muted)" style={{ transform: L('none', 'scaleX(-1)') }} /></Link>
        <Link to="/messages" className="tx"><div className="tx-icon"><Icon name="key" size={18} /></div><span className="tx-main">{L('Phone messages (codes)', 'رسايل الموبايل (الأكواد)')}</span><Icon name="chevron" size={18} color="var(--muted)" style={{ transform: L('none', 'scaleX(-1)') }} /></Link>
        <Link to="/change-password" className="tx"><div className="tx-icon"><Icon name="key" size={18} /></div><span className="tx-main">{L('Change password', 'تغيير الباسورد')}</span><Icon name="chevron" size={18} color="var(--muted)" style={{ transform: L('none', 'scaleX(-1)') }} /></Link>
        <button type="button" className="tx" style={{ width: '100%', background: 'none', border: 0, cursor: 'pointer', fontSize: 15, color: 'var(--text)' }} onClick={toggleSound} role="switch" aria-checked={sound}>
          <div className="tx-icon"><Icon name="bell" size={18} /></div>
          <span className="tx-main">{L('Sounds', 'الأصوات')}</span>
          <span className={`badge ${sound ? 'ok' : ''}`}>{sound ? L('On', 'شغالة') : L('Off', 'مقفولة')}</span>
        </button>
        <button type="button" className="tx" style={{ width: '100%', background: 'none', border: 0, cursor: 'pointer', fontSize: 15 }} onClick={logout}>
          <div className="tx-icon"><Icon name="logout" size={18} color="var(--bad)" /></div><span className="tx-main bad">{L('Log out', 'خروج')}</span>
        </button>
      </div>
      

      {opening && !tg.loading && !phonePending && <OpenAccount onClose={() => setOpening(false)} onDone={accounts.reload} />}
      {pinSheet && <SetPin change={pin.data?.set} onClose={() => setPinSheet(false)} onDone={() => { setPinSheet(false); pin.reload(); }} />}
    </main>
  );
}

function OpenAccount({ onClose, onDone }) {
  const L = useL();
  const toast = useToast();
  const [type, setType] = useState('SAVINGS');
  const [deposit, setDeposit] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (e) => {
    e.preventDefault();
    if (!(Number(deposit) >= 100)) return setError(L('The first deposit must be at least EGP 100.', 'أول إيداع لازم يكون 100 جنيه على الأقل.'));
    setBusy(true);
    try {
      const a = await post('/api/accounts', { type, initialDeposit: deposit });
      toast(L(`Your ${typeLabel[a.type].toLowerCase()} ${a.maskedNumber} is ready.`, `${typeLabel[a.type]} ${a.maskedNumber} جاهز.`));
      onDone();
      onClose();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const options = [
    { v: 'SAVINGS', title: L('Savings', 'توفير'), ar: 'القرش الأبيض', text: L('No interest. Up to 30 withdrawals or transfers a month. Great for goals.', 'من غير فوايد. لحد 30 سحب أو تحويل في الشهر. مناسب للأهداف.') },
    { v: 'CURRENT', title: L('Current', 'جاري'), ar: 'للمصروف اليومي', text: L('For everyday spending. No monthly limit, overdraft up to EGP 2,000.', 'للمصروف اليومي. من غير حد شهري، وسحب على المكشوف لحد 2,000 جنيه.') },
  ];

  return (
    <Sheet title={L('Open an account', 'افتح حساب')} onClose={onClose}>
      <form className="stack-lg" onSubmit={submit} noValidate>
        <fieldset className="stack" style={{ border: 0, padding: 0, margin: 0, gap: 8 }}>
          <legend className="label" style={{ marginBottom: 8 }}>{L('Account type', 'نوع الحساب')}</legend>
          {options.map((o) => (
            <label key={o.v} className="card tight stack" style={{ gap: 4, cursor: 'pointer', borderColor: type === o.v ? 'var(--primary-text)' : undefined }}>
              <input type="radio" name="type" className="sr-only" checked={type === o.v} onChange={() => setType(o.v)} />
              <div className="between"><h3>{o.title}</h3><Proverb style={{ fontSize: 16 }}>{o.ar}</Proverb></div>
              <p className="small muted">{o.text}</p>
            </label>
          ))}
        </fieldset>
        <div className="field">
          <label htmlFor="deposit">{L('First deposit', 'أول إيداع')}</label>
          <AmountInput id="deposit" value={deposit} onChange={setDeposit} />
          <p className="hint">{L('At least EGP 100.', '100 جنيه على الأقل.')}</p>
        </div>
        {error && <p className="error-text">{error}</p>}
        <button className="btn primary block" disabled={busy}>{busy ? L('Opening…', 'بيفتح…') : L('Open account', 'افتح الحساب')}</button>
      </form>
    </Sheet>
  );
}

/** New customers confirm on Telegram that the mobile number they signed up with is theirs (REG-1, NTF-3). */
function PhoneCheck({ onVerified }) {
  const L = useL();
  const toast = useToast();
  const [waiting, setWaiting] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!waiting) return undefined;
    const id = setInterval(async () => {
      try {
        const s = await get('/api/me/telegram');
        if (!s.phoneCheck) {
          clearInterval(id);
          toast(L('Your mobile number is confirmed.', 'رقم موبايلك اتأكد.'));
          onVerified();
        }
      } catch { /* try again on the next tick */ }
    }, 3000);
    return () => clearInterval(id);
  }, [waiting]); // eslint-disable-line react-hooks/exhaustive-deps

  const open = async () => {
    setError('');
    try {
      const r = await post('/api/me/telegram/link');
      window.open(r.url, '_blank');
      setWaiting(true);
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <section className="card stack" data-testid="phone-check" style={{ borderColor: 'var(--copper)' }}>
      <h2 style={{ margin: 0 }}>{L('Confirm your mobile number', 'أكّد رقم موبايلك')}</h2>
      <p className="small muted">{L('Before you open an account, confirm on Telegram that this number is yours: open our bot, press Start, then "Share my number".',
        'قبل ما تفتح حساب، أكّد على تليجرام إن الرقم ده بتاعك: افتح البوت، دوس Start، وبعدين «شارك رقمي».')}</p>
      {error && <p className="error-text">{error}</p>}
      <button type="button" className="btn primary block" onClick={open}>{L('Open Telegram', 'افتح تليجرام')}</button>
      {waiting && <p className="tiny muted">{L('Waiting for Telegram…', 'مستنيين تليجرام…')}</p>}
    </section>
  );
}
