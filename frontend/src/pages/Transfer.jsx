import { useEffect, useState } from 'react';
import { get, post } from '../api';
import AccountPicker from '../components/AccountPicker';
import Outcome from '../components/Outcome';
import PinPad from '../components/PinPad';
import SetPin from '../components/SetPin';
import { AmountInput, ErrorCard, Skeleton, TopBar, useLoader } from '../components/ui';
import { egp, typeLabel } from '../format';
import { useL } from '../prefs';

const FEE = 2;

/** Transfer flow: details → review → result (done, code, or held). */
export default function Transfer() {
  const L = useL();
  const accounts = useLoader(() => get('/api/accounts'));
  const [step, setStep] = useState('form');
  const [form, setForm] = useState({ fromAccountId: null, toAccountNumber: '', toUsername: '', amount: '', note: '' });
  const [mode, setMode] = useState('number'); // 'number' | 'username'
  const [recipient, setRecipient] = useState(null); // { name, maskedNumber } after a username lookup
  const [errors, setErrors] = useState({});
  const [serverError, setServerError] = useState('');
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState(null);
  const [pinOpen, setPinOpen] = useState(false);
  const [needPin, setNeedPin] = useState(false);
  const [scam, setScam] = useState(null); // { message, pin, wait }
  const [scamAck, setScamAck] = useState(false);

  useEffect(() => {
    const first = accounts.data?.find((a) => a.status === 'ACTIVE');
    if (first && !form.fromAccountId) setForm((f) => ({ ...f, fromAccountId: first.id }));
  }, [accounts.data, form.fromAccountId]);

  const from = accounts.data?.find((a) => a.id === form.fromAccountId);
  const number = form.toAccountNumber.replace(/\s/g, '');
  const username = form.toUsername.trim().replace(/^@/, '').toLowerCase();
  const ownTarget = mode === 'number' ? accounts.data?.find((a) => a.accountNumber === number) : null;
  const fee = ownTarget ? 0 : FEE;
  const total = Number(form.amount || 0) + fee;

  const validate = () => {
    const e = {};
    if (!from) e.from = L('Choose an account.', 'اختار حساب.');
    if (mode === 'username') {
      if (!/^[a-z0-9._]{3,30}$/.test(username)) e.to = L('Enter a username (3-30 letters, numbers, dots or underscores).', 'اكتب اسم مستخدم (من 3 لـ 30 حرف أو رقم أو نقطة أو _).');
    } else if (!/^\d{12}$/.test(number)) e.to = L('Account numbers are 12 digits.', 'رقم الحساب 12 رقم.');
    else if (from && number === from.accountNumber) e.to = L("You can't send to the same account.", 'مينفعش تحوّل لنفس الحساب.');
    if (!(Number(form.amount) > 0)) e.amount = L('Enter an amount.', 'اكتب المبلغ.');
    else if (from && total > Number(from.availableBalance)) e.amount = L(`Not enough balance. Available: ${egp(from.availableBalance)}`, `الرصيد مش كفاية. المتاح: ${egp(from.availableBalance)}`);
    setErrors(e);
    return Object.keys(e).length === 0;
  };

  const continueToReview = async (e) => {
    e.preventDefault();
    if (!validate()) return;
    if (mode !== 'username') { setStep('review'); return; }
    setBusy(true);
    setServerError('');
    try {
      setRecipient(await post('/api/transactions/recipient', { username }));
      setStep('review');
    } catch (err) {
      setErrors({ to: err.message });
    } finally {
      setBusy(false);
    }
  };

  // Step 1: ask for the PIN. Step 2 (sendWithPin) sends the transfer with it.
  const send = () => { setServerError(''); setPinOpen(true); };

  const sendWithPin = async (pin, ack = scamAck) => {
    const proof = typeof pin === 'string' ? { pin } : pin; // PIN or { passkey }
    setBusy(true);
    try {
      const body = mode === 'username'
        ? { fromAccountId: form.fromAccountId, toUsername: username, amount: form.amount, note: form.note, ...proof, scamAck: ack }
        : { fromAccountId: form.fromAccountId, toAccountNumber: number, amount: form.amount, note: form.note, ...proof, scamAck: ack };
      const r = await post('/api/transactions/transfer', body);
      setPinOpen(false);
      setResult(r);
      setStep('result');
    } catch (err) {
      if (err.code === 'PIN_WRONG') throw err; // stays on the pad
      setPinOpen(false);
      if (err.code === 'PIN_NOT_SET') { setNeedPin(true); return; }
      if (err.code === 'SCAM_WARNING') { setScam({ message: err.message, pin, wait: 10 }); return; }
      setServerError(err.message);
      if (err.code !== 'PIN_LOCKED') setStep('form');
    } finally {
      setBusy(false);
    }
  };

  if (step === 'result') {
    return <main className="page narrow"><Outcome result={result} title={L('Transfer', 'التحويل')} /></main>;
  }

  return (
    <main className="page narrow">
      <TopBar title={step === 'form' ? L('Transfer', 'تحويل') : L('Review transfer', 'راجع التحويل')}
        onBack={step === 'review' ? () => setStep('form') : undefined} />
      {accounts.loading && <Skeleton height={300} />}
      {accounts.error && <ErrorCard error={accounts.error} onRetry={accounts.reload} />}
      {serverError && <div role="alert" className="alert bad small">{serverError}</div>}

      {accounts.data && step === 'form' && (
        <form className="stack-lg" onSubmit={continueToReview} noValidate>
          <AccountPicker accounts={accounts.data} value={form.fromAccountId} onChange={(id) => setForm({ ...form, fromAccountId: id })} />
          {errors.from && <p className="error-text">{errors.from}</p>}
          <div className="seg" role="tablist" aria-label={L('Send to', 'هتحوّل بـ')}>
            <button type="button" role="tab" aria-selected={mode === 'number'} className={mode === 'number' ? 'on' : ''}
              onClick={() => { setMode('number'); setErrors({}); }}>{L('Account number', 'رقم الحساب')}</button>
            <button type="button" role="tab" aria-selected={mode === 'username'} className={mode === 'username' ? 'on' : ''}
              onClick={() => { setMode('username'); setErrors({}); }}>{L('Username', 'اسم المستخدم')}</button>
          </div>
          {mode === 'username' ? (
            <div className="field">
              <label htmlFor="toUser">{L("Recipient's username", 'اسم المستخدم اللي هتحوّله')}</label>
              <input id="toUser" className={`input${errors.to ? ' invalid' : ''}`} dir="ltr" autoCapitalize="none" autoCorrect="off" spellCheck={false}
                placeholder="sara.mahmoud" value={form.toUsername} onChange={(e) => setForm({ ...form, toUsername: e.target.value })} />
              {errors.to ? <p className="error-text">{errors.to}</p>
                : <p className="hint">{L("You'll see the name before sending. Money goes to their current account · fee EGP 2.00", 'هتشوف الاسم قبل ما تبعت. الفلوس بتروح على حسابه الجاري · الرسوم 2 جنيه')}</p>}
            </div>
          ) : (
          <div className="field">
            <label htmlFor="to">{L('To account number', 'رقم الحساب اللي هتحوّله')}</label>
            <input id="to" className={`input num${errors.to ? ' invalid' : ''}`} inputMode="numeric" placeholder="1001 2345 6789"
              value={form.toAccountNumber} onChange={(e) => setForm({ ...form, toAccountNumber: e.target.value.replace(/[^\d\s]/g, '') })} />
            {errors.to ? <p className="error-text">{errors.to}</p>
              : <p className="hint">{ownTarget ? L(`Your own ${typeLabel[ownTarget.type].toLowerCase()} · no fee`, `${typeLabel[ownTarget.type]} بتاعك · من غير رسوم`) : L('Transfers to other people cost EGP 2.00', 'التحويل لحد تاني رسومه 2 جنيه')}</p>}
            {accounts.data.length > 1 && (
              <div className="chips">
                {accounts.data.filter((a) => a.id !== form.fromAccountId).map((a) => (
                  <button key={a.id} type="button" className="chip" onClick={() => setForm({ ...form, toAccountNumber: a.accountNumber })}>
                    {L(`My ${a.type.toLowerCase()}`, typeLabel[a.type])} {a.maskedNumber}
                  </button>
                ))}
              </div>
            )}
          </div>
          )}
          <div className="field">
            <label htmlFor="amount">{L('Amount', 'المبلغ')}</label>
            <AmountInput id="amount" value={form.amount} invalid={!!errors.amount} onChange={(v) => setForm({ ...form, amount: v })} />
            {errors.amount && <p className="error-text">{errors.amount}</p>}
          </div>
          <div className="field">
            <label htmlFor="note">{L('Note (optional)', 'ملاحظة (اختياري)')}</label>
            <input id="note" className="input" maxLength={120} placeholder={L('Rent share', 'نصيبي في الإيجار')} value={form.note}
              onChange={(e) => setForm({ ...form, note: e.target.value })} />
          </div>
          <button className="btn primary block" disabled={busy}>{busy ? L('Checking…', 'بيتأكد…') : L('Continue', 'كمّل')}</button>
        </form>
      )}

      {accounts.data && step === 'review' && (
        <div className="stack-lg">
          <div className="card stack" style={{ gap: 14 }}>
            <div className="stack" style={{ alignItems: 'center', gap: 4, padding: '8px 0' }}>
              <p className="small muted">{L("You're sending", 'هتحوّل')}</p>
              <p className="num" style={{ fontSize: 32, fontWeight: 700 }}>{egp(form.amount)}</p>
            </div>
            <hr className="divider" />
            <div className="between small"><span className="muted">{L('From', 'من')}</span><span>{typeLabel[from.type]} {from.maskedNumber}</span></div>
            <div className="between small"><span className="muted">{L('To', 'لـ')}</span><span className="num">{mode === 'username' && recipient ? <><b dir="auto">{recipient.name}</b> <span dir="ltr">@{username}</span> · {recipient.maskedNumber}</> : ownTarget ? `${L('Your', 'حسابك')} ${ownTarget.maskedNumber}` : `•••• ${number.slice(-4)}`}</span></div>
            <div className="between small"><span className="muted">{L('Fee', 'الرسوم')}</span><span className="num">{egp(fee)}</span></div>
            {form.note && <div className="between small"><span className="muted">{L('Note', 'ملاحظة')}</span><span>{form.note}</span></div>}
            <hr className="divider" />
            <div className="between"><span style={{ fontWeight: 600 }}>{L('Total', 'الإجمالي')}</span><span className="num" style={{ fontWeight: 700 }}>{egp(total)}</span></div>
          </div>
          <p className="tiny muted" style={{ textAlign: 'center' }}>{L('Fraud Guard checks every transfer before it leaves your account.', 'Fraud Guard بيراجع كل تحويل قبل ما يخرج من حسابك.')}</p>
          <div className="stack">
            <button type="button" className="btn primary block" disabled={busy} onClick={send}>{busy ? L('Sending…', 'بيحوّل…') : L(`Send ${egp(form.amount)}`, `حوّل ${egp(form.amount)}`)}</button>
            <button type="button" className="btn block" disabled={busy} onClick={() => setStep('form')}>{L('Edit', 'تعديل')}</button>
          </div>
        </div>
      )}
      {pinOpen && (
        <PinPad title={L('Enter your PIN', 'اكتب الرقم السري')} busy={busy}
          subtitle={L(`To send ${egp(form.amount)}`, `علشان تحوّل ${egp(form.amount)}`)}
          onComplete={sendWithPin} onClose={() => !busy && setPinOpen(false)} allowPasskey />
      )}
      {scam && <ScamWarning scam={scam} onCancel={() => { setScam(null); setStep('form'); }}
        onContinue={() => { const p = scam.pin; setScam(null); setScamAck(true); sendWithPin(p, true); }} />}
      {needPin && <SetPin onClose={() => setNeedPin(false)} onDone={() => { setNeedPin(false); setPinOpen(true); }} />}
    </main>
  );
}

/** Scam shield: read, wait 10 seconds, and confirm you really know the person. */
function ScamWarning({ scam, onCancel, onContinue }) {
  const L = useL();
  const [left, setLeft] = useState(scam.wait);
  const [know, setKnow] = useState(false);
  useEffect(() => { const t = setInterval(() => setLeft((x) => Math.max(0, x - 1)), 1000); return () => clearInterval(t); }, []);
  return (
    <div className="overlay">
      <div className="sheet" role="alertdialog" aria-modal="true" data-testid="scam-warning">
        <h2 style={{ color: 'var(--bad)', margin: 0 }}>{L('Stop — this may be a scam', 'استنى، ده ممكن يكون نصب')}</h2>
        <p className="small">{scam.message}</p>
        <ul className="small" style={{ paddingInlineStart: 18, margin: 0 }}>
          <li>{L('The bank never calls to ask for a transfer, a code or your PIN.', 'البنك عمره ما بيكلمك يطلب تحويل أو كود أو رقم سري.')}</li>
          <li>{L('Real prizes never ask you to pay a fee first.', 'مفيش جايزة حقيقية بتطلب منك تدفع رسوم الأول.')}</li>
          <li>{L('"Guaranteed profit" investments are a trap.', 'الاستثمار «المضمون» فخ.')}</li>
        </ul>
        <label className="row small" style={{ gap: 8 }}><input type="checkbox" checked={know} onChange={(e) => setKnow(e.target.checked)} /> {L('I know this person and nobody is pressuring me.', 'أنا عارف الشخص ده ومحدش بيضغط عليّا.')}</label>
        <button type="button" className="btn danger block" disabled={!know || left > 0} onClick={onContinue}>
          {left > 0 ? L(`Wait ${left}s`, `استنى ${left} ثانية`) : L('Send anyway', 'ابعت برضه')}</button>
        <button type="button" className="btn primary block" onClick={onCancel}>{L("Don't send", 'ماتبعتش')}</button>
      </div>
    </div>
  );
}
