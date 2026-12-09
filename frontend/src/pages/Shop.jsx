import { useState } from 'react';
import { Link } from 'react-router-dom';
import { CheckCircle2, CreditCard, GraduationCap, Headphones, Lock, ShoppingBasket, Zap } from 'lucide-react';
import { post } from '../api';
import { TopBar } from '../components/ui';
import { egp, onlyDigits } from '../format';
import { useL } from '../prefs';

/**
 * A demo online shop (the merchant). It knows nothing about the customer: it sends the card details,
 * and the bank sends a 3-D Secure code to the card owner's phone, Telegram or e-mail.
 */
const ITEMS = [
  { id: 'grocery', merchant: 'Nile Hyper', icon: ShoppingBasket, ar: 'طلب بقالة الأسبوع', en: 'Weekly groceries', price: 640 },
  { id: 'course', merchant: 'Masar Course Hub', icon: GraduationCap, ar: 'كورس Software Testing', en: 'Software Testing course', price: 1200 },
  { id: 'bill', merchant: 'Cairo Electric bill', icon: Zap, ar: 'فاتورة الكهربا', en: 'Electricity bill', price: 385 },
  { id: 'gadget', merchant: 'Ershein Gadgets', icon: Headphones, ar: 'سماعة بلوتوث', en: 'Bluetooth headphones', price: 950 },
];

export default function Shop() {
  const L = useL();
  const [item, setItem] = useState(null);
  const [f, setF] = useState({ number: '', expiry: '', cvv: '' });
  const [pay, setPay] = useState(null); // { paymentId, devCode? }
  const [code, setCode] = useState('');
  const [done, setDone] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const fmtNumber = (v) => v.replace(/\D/g, '').slice(0, 16).replace(/(\d{4})(?=\d)/g, '$1 ');
  const fmtExpiry = (v) => { const d = v.replace(/\D/g, '').slice(0, 4); return d.length > 2 ? `${d.slice(0, 2)}/${d.slice(2)}` : d; };

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true); setError('');
    try {
      setPay(await post('/api/shop/pay', { merchant: item.merchant, amount: item.price, ...f, number: f.number.replace(/\s/g, '') }));
    } catch (err) { setError(err.message); } finally { setBusy(false); }
  };
  const confirm = async (e) => {
    e.preventDefault();
    setBusy(true); setError('');
    try {
      const r = await post(`/api/shop/pay/${pay.paymentId}/confirm`, { code });
      if (r.status === 'PAID') setDone(r);
      else if (r.status === 'DECLINED') { setPay(null); setCode(''); setError(r.message); }
      else setError(r.message);
    } catch (err) { setError(err.message); } finally { setBusy(false); }
  };
  const reset = () => { setItem(null); setPay(null); setDone(null); setCode(''); setError(''); };

  return (
    <main className="page narrow" data-testid="shop">
      <TopBar title={L('Ershein shop (demo)', 'متجر قرشين (تجريبي)')} onBack={item && !done ? reset : undefined} />

      {done ? (
        <section className="card stack" style={{ alignItems: 'center', textAlign: 'center' }} data-testid="shop-done">
          <CheckCircle2 size={56} color="var(--good)" />
          <h2>{L('Payment done', 'الدفع تم')}</h2>
          <p className="num" style={{ fontSize: 28, fontWeight: 800 }}>{egp(done.amount)}</p>
          <p className="small muted">{done.merchant} · <span className="num" dir="ltr">{done.reference}</span></p>
          <p className="small muted">{L('It is in your expenses already.', 'واتسجّل في مصاريفك أوتوماتيك.')}</p>
          <div className="row" style={{ gap: 8 }}>
            <button type="button" className="btn" onClick={reset}>{L('Buy something else', 'اشتري حاجة تانية')}</button>
            <Link to="/card" className="btn primary">{L('My card', 'كارتي')}</Link>
          </div>
        </section>
      ) : !item ? (
        <>
          <p className="small muted">{L('Pick something and pay with your Ershein card. Nothing real is bought.', 'اختار حاجة وادفع بكارت قرشين. مفيش حاجة بتتشحن بجد.')}</p>
          <div className="shop-grid">
            {ITEMS.map((it) => (
              <button key={it.id} type="button" className="card shop-item" onClick={() => setItem(it)} data-testid={`shop-${it.id}`}>
                <span className="qa-icon"><it.icon size={22} /></span>
                <span className="small" style={{ fontWeight: 600 }}>{L(it.en, it.ar)}</span>
                <span className="tiny muted">{it.merchant}</span>
                <span className="num" style={{ fontWeight: 700 }}>{egp(it.price)}</span>
              </button>
            ))}
          </div>
        </>
      ) : !pay ? (
        <form className="card stack" onSubmit={submit} data-testid="shop-checkout">
          <div className="between"><span className="small" style={{ fontWeight: 600 }}>{L(item.en, item.ar)}</span><span className="num" style={{ fontWeight: 700 }}>{egp(item.price)}</span></div>
          <p className="tiny muted">{item.merchant}</p>
          <div className="field"><label htmlFor="sh-num">{L('Card number', 'رقم الكارت')}</label>
            <div className="input-icon"><CreditCard size={18} /><input id="sh-num" className="input num" dir="ltr" inputMode="numeric" autoComplete="cc-number" placeholder="9818 •••• •••• ••••"
              value={f.number} onChange={(e) => setF({ ...f, number: fmtNumber(e.target.value) })} /></div></div>
          <div className="row" style={{ gap: 8 }}>
            <div className="field" style={{ flex: 1 }}><label htmlFor="sh-exp">{L('Expiry', 'الانتهاء')}</label>
              <input id="sh-exp" className="input num" dir="ltr" inputMode="numeric" autoComplete="cc-exp" placeholder="MM/YY" value={f.expiry} onChange={(e) => setF({ ...f, expiry: fmtExpiry(e.target.value) })} /></div>
            <div className="field" style={{ flex: 1 }}><label htmlFor="sh-cvv">CVV</label>
              <input id="sh-cvv" className="input num" dir="ltr" inputMode="numeric" autoComplete="cc-csc" maxLength={3} placeholder="•••" value={f.cvv} onChange={(e) => setF({ ...f, cvv: e.target.value.replace(/\D/g, '') })} /></div>
          </div>
          {error && <p className="error-text" role="alert" data-testid="shop-error">{error}</p>}
          <button type="submit" className="btn primary block" disabled={busy || f.number.length < 19 || f.expiry.length < 5 || f.cvv.length < 3}>
            <Lock size={16} /> {L(`Pay ${egp(item.price)}`, `ادفع ${egp(item.price)}`)}
          </button>
          <p className="tiny muted">{L('Get the numbers from Ershein card → Show.', 'الأرقام هتلاقيها في كارت قرشين ← إظهار.')}</p>
        </form>
      ) : (
        <form className="card stack" onSubmit={confirm} data-testid="shop-3ds">
          <div className="row" style={{ gap: 8 }}><Lock size={18} color="var(--copper)" /><h2 style={{ margin: 0 }}>{L('Confirm it is you', 'أكّد إنه إنت')}</h2></div>
          <p className="small muted">{L('Your bank sent a 6-digit code to your messages, Telegram and e-mail.', 'البنك بعتلك كود 6 أرقام في الرسايل وعلى تليجرام والإيميل.')}</p>
          <input className="input num" dir="ltr" inputMode="numeric" autoComplete="one-time-code" autoFocus placeholder="••••••" value={code} onChange={(e) => setCode(onlyDigits(e.target.value, 6))} aria-label={L('Code', 'الكود')} />
          {pay.devCode && <p className="tiny muted" data-testid="shop-devcode">Test mode: {pay.devCode}</p>}
          {error && <p className="error-text" role="alert" data-testid="shop-error">{error}</p>}
          <button type="submit" className="btn primary block" disabled={busy || code.length !== 6}>{L('Confirm payment', 'أكّد الدفع')}</button>
          <Link to="/messages" className="small">{L('Open my messages', 'افتح رسايلي')}</Link>
        </form>
      )}
    </main>
  );
}
