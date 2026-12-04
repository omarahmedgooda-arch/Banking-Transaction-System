import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import Icon from './Icon';
import { Proverb } from './ui';
import { get, post } from '../api';
import { egp, time } from '../format';
import { useToast } from './Toast';
import { play } from '../sound';
import { useL } from '../prefs';
import { localize } from '../serverText';

/** What the customer sees after sending money: done, enter a code, or held for review. */
export default function Outcome({ result, title = 'Transfer' }) {
  const [tx, setTx] = useState(result.transaction);
  const reasons = result.risk?.reasons || [];

  if (tx.status === 'COMPLETED') return <Done tx={tx} title={title} />;
  if (tx.status === 'PENDING_OTP') return <OtpPanel tx={tx} reasons={reasons} score={result.risk?.score} onFinish={setTx} />;
  if (tx.status === 'PENDING_REVIEW') return <Held tx={tx} reasons={reasons} score={result.risk?.score} onFinish={setTx} />;
  return <Cancelled tx={tx} />;
}

export function Done({ tx, title }) {
  const L = useL();
  useEffect(() => {
    play('success');
  }, []);
  return (
    <div className="stack-lg" style={{ alignItems: 'center', textAlign: 'center', paddingTop: 24 }}>
      <div className="tx-icon" style={{ width: 76, height: 76, borderRadius: 24, background: 'var(--ok-bg)' }}>
        <Icon name="check" size={36} color="var(--ok)" stroke={2.2} />
      </div>
      <div className="stack" style={{ gap: 6 }}>
        <h1>{L(`${title} done`, `${title} تم`)}</h1>
        <p className="num" style={{ fontSize: 30, fontWeight: 700 }}>{egp(tx.amount)}</p>
        {Number(tx.fee) > 0 && <p className="small muted">{L('Fee', 'الرسوم')} {egp(tx.fee)}</p>}
      </div>
      <div className="card" style={{ width: '100%', textAlign: 'start' }}>
        <div className="between small"><span className="muted">{L('Reference', 'الرقم المرجعي')}</span><span className="num">{tx.reference}</span></div>
        <div className="between small" style={{ marginTop: 10 }}><span className="muted">{L('Time', 'الوقت')}</span><span>{time(tx.completedAt || tx.createdAt)}</span></div>
      </div>
      <Link className="btn primary block" to={`/tx/${tx.id}/receipt`} data-testid="receipt-btn">{L('View receipt', 'الإيصال')}</Link>
      <Link className="btn block" to="/accounts">{L('Back to accounts', 'رجوع لحساباتي')}</Link>
    </div>
  );
}

function Cancelled({ tx }) {
  const L = useL();
  useEffect(() => {
    play('alert');
  }, []);
  return (
    <div className="stack-lg" style={{ alignItems: 'center', textAlign: 'center', paddingTop: 24 }}>
      <div className="tx-icon" style={{ width: 76, height: 76, borderRadius: 24, background: 'var(--bad-bg)' }}>
        <Icon name="shieldX" size={34} color="var(--bad)" />
      </div>
      <h1>{L('Transfer cancelled', 'التحويل اتلغى')}</h1>
      <Proverb lg>الحرص واجب</Proverb>
      <p className="muted small">{L('Nothing left your account. Reference', 'مفيش فلوس خرجت من حسابك. الرقم المرجعي')} {tx.reference}.</p>
      <Link className="btn primary block" to="/accounts">{L('Back to accounts', 'رجوع لحساباتي')}</Link>
    </div>
  );
}

export function Reasons({ reasons, score }) {
  const L = useL();
  if (!reasons?.length) return null;
  return (
    <div className="card stack">
      <div className="between">
        <h3>{L("Why we're checking", 'ليه بنراجع')}</h3>
        {score != null && <span className={`badge ${score >= 60 ? 'bad' : 'warn'}`}>{L('Risk', 'الخطر')} {score} / 100</span>}
      </div>
      {score != null && (
        <div className={`progress ${score >= 60 ? 'bad' : ''}`}>
          <div style={{ width: `${score}%`, background: score >= 60 ? undefined : 'var(--warn)' }} />
        </div>
      )}
      {reasons.map((r) => (
        <div key={r.ruleId} className="row" style={{ alignItems: 'baseline' }}>
          <span className="tiny num" style={{ width: 30, fontWeight: 600, color: score >= 60 ? 'var(--bad)' : 'var(--warn)' }}>+{r.points}</span>
          <p className="small">{localize(r.reason)}</p>
        </div>
      ))}
    </div>
  );
}

/** Six-box code entry, with the simulated SMS that delivered the code. */
export function OtpPanel({ tx, reasons, score, onFinish }) {
  const L = useL();
  const [mailOn, setMailOn] = useState(false);
  useEffect(() => { get('/api/config').then((c) => setMailOn(!!c.mail)).catch(() => {}); }, []);
  const [digits, setDigits] = useState(['', '', '', '', '', '']);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [left, setLeft] = useState(() => Math.max(0, 120 - Math.floor((Date.now() - tx.createdAt) / 1000)));
  const refs = useRef([]);
  const toast = useToast();

  useEffect(() => {
    play('otp');
    const timer = setInterval(() => setLeft((s) => Math.max(0, s - 1)), 1000);
    return () => clearInterval(timer);
  }, []);

  const setDigit = (i, v) => {
    const clean = v.replace(/\D/g, '');
    if (clean.length > 1) {
      const next = clean.slice(0, 6).split('');
      setDigits([...next, ...Array(6 - next.length).fill('')]);
      refs.current[Math.min(next.length, 5)]?.focus();
      return;
    }
    const next = [...digits];
    next[i] = clean;
    setDigits(next);
    if (clean && i < 5) refs.current[i + 1]?.focus();
  };

  const submit = async (e) => {
    e.preventDefault();
    const code = digits.join('');
    if (code.length !== 6) {
      setError(L('Enter all 6 digits.', 'اكتب الـ 6 أرقام.'));
      return;
    }
    setBusy(true);
    setError('');
    try {
      const r = await post(`/api/transactions/${tx.id}/otp`, { code });
      if (r.success) {
        toast(L('Confirmed. Money sent.', 'اتأكد. الفلوس اتبعتت.'));
        onFinish(r.transaction);
      } else if (r.transaction.status === 'REJECTED') {
        onFinish(r.transaction);
      } else {
        setError(localize(r.message));
        setDigits(['', '', '', '', '', '']);
        refs.current[0]?.focus();
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="stack-lg" onSubmit={submit}>
      <div className="stack" style={{ alignItems: 'center', textAlign: 'center', gap: 10 }}>
        <div className="tx-icon" style={{ width: 68, height: 68, borderRadius: 22, background: 'var(--warn-bg)' }}>
          <Icon name="key" size={30} color="var(--warn)" />
        </div>
        <h1>{L("Confirm it's you", 'أكّد إنه إنت')}</h1>
        <Proverb lg>الحرص واجب</Proverb>
        <p className="small muted">{L(`We sent a 6-digit code outside this screen — to your phone as a notification and SMS${mailOn ? ', and to your e-mail' : ''} — to confirm ${egp(tx.amount)}.`,
          `بعتنالك كود 6 أرقام بره الشاشة دي: إشعار ورسالة على موبايلك${mailOn ? ' وإيميلك' : ''}، علشان تأكد ${egp(tx.amount)}.`)}</p>
      </div>

      <div className="alert small" style={{ background: 'var(--card)' }}>
        <Icon name="shield" size={16} color="var(--copper)" style={{ marginTop: 2 }} />
        <p className="small">{L('We never show the code on the same screen as the transfer, so someone using your app can\'t confirm it alone. In this demo the SMS arrives in ',
          'عمرنا ما بنعرض الكود في نفس شاشة التحويل، علشان لو حد فاتح تطبيقك مايقدرش يأكد لوحده. في النسخة التجريبية الرسالة بتوصل في ')}
          <Link to="/messages" target="_blank" rel="noreferrer" style={{ fontWeight: 600 }}>{L('Phone messages', 'رسايل الموبايل')}</Link>.</p>
      </div>

      <div className="stack">
        <label className="label" htmlFor="otp-0">{L('Verification code', 'كود التأكيد')}</label>
        <div className="otp">
          {digits.map((d, i) => (
            <input key={i} id={`otp-${i}`} ref={(el) => (refs.current[i] = el)} value={d} inputMode="numeric"
              autoComplete={i === 0 ? 'one-time-code' : 'off'} aria-label={`Digit ${i + 1}`} maxLength={6}
              onChange={(e) => setDigit(i, e.target.value)}
              onKeyDown={(e) => e.key === 'Backspace' && !d && i > 0 && refs.current[i - 1]?.focus()} />
          ))}
        </div>
        <div className="between">
          {error ? <p className="error-text">{error}</p> : <span />}
          <span className={`tiny num ${left < 30 ? 'bad' : 'muted'}`}>
            {left > 0 ? `${L('Expires in', 'بينتهي بعد')} ${Math.floor(left / 60)}:${String(left % 60).padStart(2, '0')}` : L('Code expired', 'الكود انتهى')}
          </span>
        </div>
      </div>

      <Reasons reasons={reasons} score={score} />
      <button className="btn primary block" disabled={busy}>{busy ? L('Checking…', 'بيتأكد…') : L('Confirm', 'تأكيد')}</button>
    </form>
  );
}

/** "Sedo w estareya7": the transfer is paused until an officer reviews it. */
export function Held({ tx, reasons, score }) {
  const L = useL();

  useEffect(() => {
    play('alert');
  }, []);

  return (
    <div className="stack-lg">
      <div className="stack" style={{ alignItems: 'center', textAlign: 'center', gap: 10 }}>
        <div className="tx-icon" style={{ width: 72, height: 72, borderRadius: 22, background: 'var(--card)', border: '1px solid var(--line)' }}>
          <Icon name="shieldAlert" size={34} color="var(--bad)" />
        </div>
        <h1>{L('Transfer on hold', 'التحويل متوقف')}</h1>
        <Proverb>الباب اللي يجيلك منه الريح، سدّه واستريح</Proverb>
        <p className="small muted">{L('We paused this transfer until a bank officer reviews it. Your money is held, not sent.', 'وقفنا التحويل لحد ما موظف البنك يراجعه. فلوسك محجوزة، مش متبعتة.')}</p>
      </div>
      <div className="card stack">
        <div className="between"><span className="small muted">{L('Amount', 'المبلغ')}</span><span className="num" style={{ fontSize: 20, fontWeight: 700 }}>{egp(tx.amount)}</span></div>
        <div className="between small"><span className="muted">{L('Reference', 'الرقم المرجعي')}</span><span className="num">{tx.reference}</span></div>
      </div>
      <Reasons reasons={reasons} score={score} />
      <div className="alert small" style={{ background: 'var(--card)' }}>
        <Icon name="bell" size={16} color="var(--copper)" style={{ marginTop: 2 }} />
        <p className="small">{L('We sent you a notification to ask if this was really you. Answer it from Notifications on your phone — not from this screen.',
          'بعتنالك إشعار نسألك فيه لو ده فعلًا إنت. جاوب عليه من الإشعارات على موبايلك، مش من الشاشة دي.')}</p>
      </div>
      <Link className="btn primary block" to="/accounts">{L('Back to accounts', 'رجوع لحساباتي')}</Link>
    </div>
  );
}
