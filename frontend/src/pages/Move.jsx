import { useEffect, useState } from 'react';
import { Link, Navigate, useParams } from 'react-router-dom';
import { Banknote, Clock, Copy, CreditCard, Landmark } from 'lucide-react';
import { get, post } from '../api';
import AccountPicker from '../components/AccountPicker';
import PinPad from '../components/PinPad';
import SetPin from '../components/SetPin';
import { useToast } from '../components/Toast';
import { AmountInput, ErrorCard, Skeleton, TopBar, useLoader } from '../components/ui';
import { dateTime, egp, onlyDigits } from '../format';
import { useL } from '../prefs';

/**
 * Money in and out like a real bank:
 *  - Deposit: cash at a branch / outlet with a reference (a teller confirms it), or a card top-up with a 3-D Secure code.
 *  - Withdraw: a cardless ATM code (money is held for 30 minutes), protected by the transfer PIN.
 */
export default function Move() {
  const L = useL();
  const { mode } = useParams();
  const deposit = mode === 'deposit';
  const accounts = useLoader(() => get('/api/accounts'));
  const requests = useLoader(() => get('/api/cash'));
  const [how, setHow] = useState('cash'); // cash | card (deposit only)
  const [accountId, setAccountId] = useState(null);
  const [value, setValue] = useState('');
  const [card, setCard] = useState({ number: '', expiry: '', cvv: '' });
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState(null); // { kind, request, code? }
  const [pending3ds, setPending3ds] = useState(null);
  const [otp, setOtp] = useState('');
  const [pinOpen, setPinOpen] = useState(false);
  const [needPin, setNeedPin] = useState(false);
  const toast = useToast();

  useEffect(() => {
    const first = accounts.data?.find((a) => a.status === 'ACTIVE');
    if (first && !accountId) setAccountId(first.id);
  }, [accounts.data, accountId]);

  if (mode !== 'deposit' && mode !== 'withdraw') return <Navigate to="/" replace />;
  const account = accounts.data?.find((a) => a.id === accountId);

  const check = () => {
    if (!account) { setError(L('Choose an account.', 'اختار حساب.')); return false; }
    if (!(Number(value) > 0)) { setError(L('Enter an amount.', 'اكتب المبلغ.')); return false; }
    if (!deposit && Number(value) % 100 !== 0) { setError(L('ATMs give 100-pound notes: choose a multiple of 100.', 'الـ ATM بيدي فئة 100: اختار مبلغ من مضاعفات الـ 100.')); return false; }
    if (!deposit && Number(value) > Number(account.availableBalance)) {
      setError(L(`Not enough balance. Available: ${egp(account.availableBalance)}`, `الرصيد مش كفاية. المتاح: ${egp(account.availableBalance)}`)); return false;
    }
    setError('');
    return true;
  };

  const submit = async (e) => {
    e.preventDefault();
    if (!check()) return;
    if (!deposit) { setPinOpen(true); return; }
    setBusy(true);
    try {
      if (how === 'cash') {
        setDone({ kind: 'cash', request: await post('/api/cash/deposit', { accountId, amount: value }) });
      } else {
        setPending3ds(await post('/api/cash/card', { accountId, amount: value, cardNumber: card.number, expiry: card.expiry, cvv: card.cvv }));
      }
      requests.reload();
    } catch (err) { setError(err.message); } finally { setBusy(false); }
  };

  const atm = async (pin) => {
    setBusy(true);
    try {
      const r = await post('/api/cash/atm', { accountId, amount: value, ...(typeof pin === 'string' ? { pin } : pin) });
      setPinOpen(false);
      setDone({ kind: 'atm', request: r.request, code: r.code });
      requests.reload(); accounts.reload();
    } catch (err) {
      if (err.code === 'PIN_WRONG') throw err;
      setPinOpen(false);
      if (err.code === 'PIN_NOT_SET') setNeedPin(true); else setError(err.message);
    } finally { setBusy(false); }
  };

  const confirm3ds = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      const r = await post(`/api/cash/card/${pending3ds.id}/confirm`, { code: otp });
      setPending3ds(null); setOtp('');
      setDone({ kind: 'card', request: r });
      accounts.reload(); requests.reload();
    } catch (err) { setError(err.message); } finally { setBusy(false); }
  };

  const cancel = async (id) => {
    try { await post(`/api/cash/${id}/cancel`); toast(L('Cancelled', 'اتلغى')); requests.reload(); accounts.reload(); } catch (err) { toast(err.message, 'bad'); }
  };

  const copy = (t) => { navigator.clipboard?.writeText(t); toast(L('Copied', 'اتنسخ')); };

  if (done) {
    const r = done.request;
    return (
      <main className="page narrow">
        <TopBar title={done.kind === 'atm' ? L('Cardless ATM code', 'كود السحب من الـ ATM') : L('Deposit', 'إيداع')} />
        <div className="card stack" style={{ alignItems: 'center', textAlign: 'center' }} data-testid="cash-result">
          {done.kind === 'cash' && <>
            <Landmark size={40} color="var(--copper)" />
            <h2>{L('Pay this reference in cash', 'ادفع الرقم المرجعي ده كاش')}</h2>
            <p className="num" dir="ltr" style={{ fontSize: 30, fontWeight: 800, letterSpacing: 2 }} data-testid="cash-ref">{r.reference}</p>
            <p className="num" style={{ fontWeight: 700 }}>{egp(r.amount)}</p>
            <p className="small muted">{L('At any Ershein branch or payment outlet within 48 hours. The money shows in your account as soon as the teller confirms it.',
              'في أي فرع لقرشين أو أي منفذ دفع خلال 48 ساعة. الفلوس هتنزل في حسابك أول ما الموظف يأكد الاستلام.')}</p>
            <button type="button" className="btn" onClick={() => copy(r.reference)}><Copy size={16} /> {L('Copy reference', 'انسخ الرقم')}</button>
          </>}
          {done.kind === 'card' && <>
            <CreditCard size={40} color="var(--ok)" />
            <h2>{L('Money added', 'الفلوس اتضافت')}</h2>
            <p className="num" style={{ fontSize: 28, fontWeight: 800 }}>{egp(r.amount)}</p>
            <p className="small muted">{L('From card', 'من الكارت')} •••• {r.cardLast4}</p>
            {r.transactionId && <Link className="btn primary" to={`/tx/${r.transactionId}/receipt`}>{L('Receipt', 'الإيصال')}</Link>}
          </>}
          {done.kind === 'atm' && <>
            <Banknote size={40} color="var(--copper)" />
            <h2>{L('Your ATM code', 'كود السحب بتاعك')}</h2>
            <p className="num" dir="ltr" style={{ fontSize: 36, fontWeight: 800, letterSpacing: 6 }} data-testid="atm-code">{done.code}</p>
            <p className="num" style={{ fontWeight: 700 }}>{egp(r.amount)}</p>
            <p className="small muted">{L('At any Ershein ATM choose "Cardless withdrawal", type your mobile number and this code. Valid 30 minutes; the money is held until then. Never share the code.',
              'من أي ATM لقرشين اختار «سحب بدون كارت»، واكتب رقم موبايلك والكود ده. صالح 30 دقيقة، والفلوس محجوزة لحد كده. ماتقولش الكود لحد.')}</p>
            <a className="btn" href="/atm" target="_blank" rel="noreferrer">{L('Open the ATM (demo)', 'افتح الـ ATM (تجريبي)')}</a>
          </>}
        </div>
        <Link className="btn block" to="/accounts">{L('Back to accounts', 'رجوع لحساباتي')}</Link>
      </main>
    );
  }

  const waiting = (requests.data || []).filter((r) => r.status === 'PENDING' && (deposit ? r.kind === 'CASH_DEPOSIT' : r.kind === 'ATM_WITHDRAW'));

  return (
    <main className="page narrow">
      <TopBar title={deposit ? L('Add money', 'إيداع') : L('Cardless ATM withdrawal', 'سحب من الـ ATM بدون كارت')} />
      {accounts.loading && <Skeleton height={260} />}
      {accounts.error && <ErrorCard error={accounts.error} onRetry={accounts.reload} />}

      {pending3ds ? (
        <form className="card stack" onSubmit={confirm3ds} data-testid="three-ds">
          <h2>{L('3-D Secure', 'تأكيد الكارت (3-D Secure)')}</h2>
          <p className="small muted">{L(`Your card bank sent a code to your phone to approve ${egp(pending3ds.amount)}.`, `بنك الكارت بعتلك كود على موبايلك علشان توافق على ${egp(pending3ds.amount)}.`)}
            {' '}<Link to="/messages" target="_blank">{L('Phone messages', 'رسايل الموبايل')}</Link></p>
          {error && <p className="error-text">{error}</p>}
          <input id="card-otp" className="input num" inputMode="numeric" dir="ltr" autoComplete="one-time-code" value={otp} onChange={(e) => setOtp(onlyDigits(e.target.value, 6))} />
          <button className="btn primary block" disabled={busy || otp.length !== 6}>{L('Approve', 'موافقة')}</button>
          <button type="button" className="btn ghost block" onClick={() => setPending3ds(null)}>{L('Cancel', 'إلغاء')}</button>
        </form>
      ) : accounts.data && (
        <form className="stack-lg" onSubmit={submit} noValidate>
          {deposit && (
            <div className="seg" role="tablist">
              <button type="button" role="tab" aria-selected={how === 'cash'} className={how === 'cash' ? 'on' : ''} onClick={() => setHow('cash')}><Landmark size={15} /> {L('Cash (branch / outlet)', 'كاش (فرع / منفذ)')}</button>
              <button type="button" role="tab" aria-selected={how === 'card'} className={how === 'card' ? 'on' : ''} onClick={() => setHow('card')}><CreditCard size={15} /> {L('Debit card', 'كارت')}</button>
            </div>
          )}
          <AccountPicker accounts={accounts.data} value={accountId} onChange={setAccountId} label={deposit ? L('To', 'في') : L('From', 'من')} />
          <div className="field">
            <label htmlFor="amount">{L('Amount', 'المبلغ')}</label>
            <AmountInput id="amount" value={value} invalid={!!error} onChange={setValue} />
            <div className="chips">
              {(deposit ? ['500', '1000', '2000', '5000'] : ['200', '500', '1000', '2000']).map((q) => (
                <button key={q} type="button" className={`chip${value === q ? ' on' : ''}`} onClick={() => setValue(q)}>{Number(q).toLocaleString()}</button>
              ))}
            </div>
          </div>
          {deposit && how === 'card' && (
            <div className="card stack" data-testid="card-form">
              <div className="field"><label htmlFor="card-number">{L('Card number', 'رقم الكارت')}</label>
                <input id="card-number" className="input num" inputMode="numeric" dir="ltr" autoComplete="off" placeholder="4242 4242 4242 4242" maxLength={19}
                  value={card.number} onChange={(e) => setCard({ ...card, number: e.target.value.replace(/[^\d ]/g, '') })} /></div>
              <div className="row" style={{ gap: 8 }}>
                <div className="field" style={{ flex: 1 }}><label htmlFor="card-exp">{L('Expiry', 'الانتهاء')}</label>
                  <input id="card-exp" className="input num" dir="ltr" placeholder="MM/YY" maxLength={5} value={card.expiry} onChange={(e) => setCard({ ...card, expiry: e.target.value })} /></div>
                <div className="field" style={{ flex: 1 }}><label htmlFor="card-cvv">CVV</label>
                  <input id="card-cvv" className="input num" type="password" inputMode="numeric" dir="ltr" maxLength={3} autoComplete="off" value={card.cvv} onChange={(e) => setCard({ ...card, cvv: e.target.value.replace(/\D/g, '') })} /></div>
              </div>
              <p className="tiny muted">{L('Demo mode: test cards only (4242 4242 4242 4242 works, 4000 0000 0000 0002 is declined). We never store card numbers.',
                'نسخة تجريبية: كروت اختبار بس (4242 4242 4242 4242 بيشتغل، و 4000 0000 0000 0002 بيترفض). عمرنا ما بنحفظ رقم الكارت.')}</p>
            </div>
          )}
          {error && <p className="error-text" role="alert">{error}</p>}
          <p className="hint">{deposit
            ? (how === 'cash' ? L('You get a reference to pay in cash. The balance goes up when the teller confirms.', 'هتاخد رقم مرجعي تدفع بيه كاش. الرصيد بيزيد لما الموظف يأكد.') : L('Up to EGP 50,000 per top-up.', 'لحد 50,000 جنيه في المرة.'))
            : L('Up to EGP 20,000 per code and 100,000 per day. Asks for your transfer PIN.', 'لحد 20,000 جنيه للكود، و 100,000 في اليوم. هيطلب الرقم السري.')}</p>
          <button className="btn primary block" disabled={busy}>
            {busy ? L('Working…', 'لحظة…') : deposit ? (how === 'cash' ? L('Get a reference', 'طلّع رقم مرجعي') : L('Add money', 'ضيف الفلوس')) : L('Get ATM code', 'طلّع كود السحب')}
          </button>
        </form>
      )}

      {waiting.length > 0 && !pending3ds && (
        <section className="card stack" data-testid="waiting-requests">
          <h3 style={{ margin: 0 }}><Clock size={16} /> {L('Waiting', 'مستنية')}</h3>
          {waiting.map((r) => (
            <div key={r.id} className="between small">
              <span className="num" dir="ltr">{r.reference} · {egp(r.amount)}</span>
              <span className="row" style={{ gap: 6 }}><span className="tiny muted">{L('until', 'لحد')} {dateTime(r.expiresAt)}</span>
                <button type="button" className="btn sm" onClick={() => cancel(r.id)}>{L('Cancel', 'إلغاء')}</button></span>
            </div>
          ))}
        </section>
      )}
      {pinOpen && <PinPad title={L('Enter your PIN', 'اكتب الرقم السري')} subtitle={L(`ATM code for ${egp(value)}`, `كود سحب ${egp(value)}`)} busy={busy} onComplete={atm} onClose={() => !busy && setPinOpen(false)} allowPasskey />}
      {needPin && <SetPin onClose={() => setNeedPin(false)} onDone={() => { setNeedPin(false); setPinOpen(true); }} />}
    </main>
  );
}
