import { useState } from 'react';
import { CircleCheck, CircleAlert, CircleX, Scale } from 'lucide-react';
import { post } from '../api';
import { money } from '../coach';
import { usePrefs } from '../prefs';
import { Sheet } from './ui';

const LOOK = {
  OK: { icon: CircleCheck, cls: 'v-ok', ar: 'مناسب', en: 'Fits' },
  OK_IF: { icon: CircleAlert, cls: 'v-warn', ar: 'مناسب بشرط', en: 'Fits, on a condition' },
  NOT_OK: { icon: CircleX, cls: 'v-bad', ar: 'مش مناسب دلوقتي', en: 'Doesn’t fit now' },
};

/** The answer to "can I spend this?": the outcome, the reasons with real numbers, and the numbers themselves. */
export function VerdictCard({ v, style }) {
  const { ar } = usePrefs();
  const look = LOOK[v.verdict] || LOOK.OK_IF;
  const Icon = look.icon;
  const reasons = ar ? v.reasonsAr : v.reasonsEn;
  return (
    <div className={`card tight stack verdict ${look.cls}`} style={{ gap: 8, boxShadow: 'none', ...style }} data-testid="verdict">
      <div className="row" style={{ gap: 10 }}>
        <Icon size={26} className="verdict-icon" />
        <div className="tx-main">
          <p style={{ fontWeight: 800 }}>{ar ? look.ar : look.en}</p>
          <p className="tiny muted">{v.what ? `${v.what} · ` : ''}<span className="num">{money(v.amount)}</span> {ar ? 'ج.م' : 'EGP'}</p>
        </div>
      </div>
      <ul className="small" style={{ margin: 0, paddingInlineStart: 18, display: 'grid', gap: 4 }}>
        {reasons.map((r, i) => <li key={i}>{r}</li>)}
      </ul>
      {v.free != null && (
        <div className="verdict-nums">
          <div><span className="tiny muted">{ar ? 'الفاضل الحر' : 'Free now'}</span><b className="num">{money(v.free)}</b></div>
          <div><span className="tiny muted">{ar ? 'في اليوم بعدها' : 'A day after'}</span><b className="num">{money(v.perDayAfter)}</b></div>
          <div><span className="tiny muted">{ar ? 'أيام فاضلة' : 'Days left'}</span><b className="num">{v.daysLeft}</b></div>
        </div>
      )}
    </div>
  );
}

/** "أقدر أصرف؟": type what and how much, get a fair answer worked out from your own numbers. */
export function VerdictSheet({ onClose }) {
  const { ar } = usePrefs();
  const L = (e, a) => (ar ? a : e);
  const [amount, setAmount] = useState('');
  const [what, setWhat] = useState('');
  const [essential, setEssential] = useState(false);
  const [v, setV] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const ask = async (e) => {
    e.preventDefault();
    setError('');
    if (!(Number(amount) > 0)) return setError(L('Enter the amount.', 'اكتب المبلغ.'));
    setBusy(true);
    try {
      setV(await post('/api/coach/verdict', { amount, what: what.trim() || null, essential }));
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };
  return (
    <Sheet title={L('Can I spend this?', 'أقدر أصرف ده؟')} onClose={onClose}>
      <form className="stack" onSubmit={ask}>
        <p className="small muted">{L('A straight answer from your own numbers: what’s left, the bills coming up and the days to go.',
          'رد واضح من أرقامك: الفاضل، والفواتير اللي جاية، والأيام الباقية.')}</p>
        <input className="input" dir="auto" maxLength={60} placeholder={L('What is it? (a jacket, an outing…)', 'إيه هو؟ (جاكيت، خروجة…)')}
          value={what} onChange={(e) => setWhat(e.target.value)} />
        <input className="input amount" inputMode="decimal" placeholder="0" value={amount} aria-label={L('Amount', 'المبلغ')}
          onChange={(e) => { const x = e.target.value.replace(/[٠-٩]/g, (d) => '٠١٢٣٤٥٦٧٨٩'.indexOf(d)).replace(/,/g, ''); if (x === '' || /^\d{0,7}(\.\d{0,2})?$/.test(x)) { setAmount(x); setV(null); } }} />
        <div className="seg">
          <button type="button" className={!essential ? 'on' : ''} onClick={() => { setEssential(false); setV(null); }}>{L('Nice to have', 'مش أساسي')}</button>
          <button type="button" className={essential ? 'on' : ''} onClick={() => { setEssential(true); setV(null); }}>{L('Essential', 'أساسي')}</button>
        </div>
        {error && <p className="error-text" role="alert">{error}</p>}
        {v ? <VerdictCard v={v} /> : <button className="btn primary block" disabled={busy}><Scale size={18} />{L('Check', 'احسبهالي')}</button>}
      </form>
    </Sheet>
  );
}
