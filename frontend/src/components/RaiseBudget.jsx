import { useEffect, useState } from 'react';
import { PiggyBank, Target, Wallet, X } from 'lucide-react';
import { get, post } from '../api';
import { egp } from '../format';
import { useL } from '../prefs';
import { useToast } from './Toast';

/** Raise this month's budget, saying where the money comes from (a goal, the savings account, or elsewhere). */
export default function RaiseBudget({ onClose, onDone, left }) {
  const L = useL();
  const toast = useToast();
  const [amount, setAmount] = useState('');
  const [source, setSource] = useState('GOAL');
  const [goalId, setGoalId] = useState('');
  const [note, setNote] = useState('');
  const [goals, setGoals] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    get('/api/goals').then((g) => {
      const list = (Array.isArray(g) ? g : g.goals || []).filter((x) => Number(x.savedAmount) > 0);
      setGoals(list);
      if (list[0]) setGoalId(String(list[0].id)); else setSource('SAVINGS');
    }).catch(() => setSource('SAVINGS'));
  }, []);

  const go = async (e) => {
    e.preventDefault();
    setBusy(true); setError('');
    try {
      const r = await post('/api/coach/budget/raise', { amount, source, goalId: source === 'GOAL' ? Number(goalId) : null, note });
      toast(L(`Budget is now ${egp(r.budget)}`, `الميزانية بقت ${egp(r.budget)}`));
      onDone?.(r);
    } catch (err) { setError(err.message); } finally { setBusy(false); }
  };

  const opts = [
    ['GOAL', Target, L('From a goal', 'من تحويشة هدف'), L('The money moves back to your account', 'الفلوس بترجع من الهدف لحسابك')],
    ['SAVINGS', PiggyBank, L('From savings account', 'من حساب التوفير'), L('Moved to your current account', 'بتتحوّل للحساب الجاري')],
    ['OTHER', Wallet, L('From somewhere else', 'من مصدر تاني'), L('A gift, extra work… only the number goes up', 'هدية، شغل زيادة… الرقم بس بيزيد')],
  ];
  const selected = goals.find((g) => String(g.id) === goalId);

  return (
    <div className="overlay" onClick={() => !busy && onClose()}>
      <form className="sheet stack" role="dialog" aria-modal="true" aria-label={L('Raise budget', 'زوّد الميزانية')} onClick={(e) => e.stopPropagation()} onSubmit={go} data-testid="raise-budget">
        <div className="between">
          <h2 style={{ margin: 0 }}>{L('Raise this month\'s budget', 'زوّد ميزانية الشهر')}</h2>
          <button type="button" className="icon-btn" aria-label={L('Close', 'إغلاق')} onClick={onClose}><X size={18} /></button>
        </div>
        {left != null && <p className="small muted">{L(`Left now: ${egp(left)}`, `الفاضل دلوقتي: ${egp(left)}`)}</p>}
        <div className="field">
          <label htmlFor="rb-amt">{L('How much more?', 'تزوّد كام؟')}</label>
          <input id="rb-amt" className="input amount num" inputMode="decimal" dir="ltr" autoFocus value={amount} onChange={(e) => setAmount(e.target.value.replace(/[^\d.]/g, ''))} />
        </div>
        <div className="chips">{[300, 500, 1000].map((n) => <button key={n} type="button" className="chip num" onClick={() => setAmount(String(n))}>{n}</button>)}</div>
        <fieldset className="stack" style={{ border: 0, padding: 0, margin: 0, gap: 8 }}>
          <legend className="small" style={{ fontWeight: 600, marginBottom: 6 }}>{L('From where?', 'منين؟')}</legend>
          {opts.map(([k, I, t, sub]) => (
            <label key={k} className="card tight row" style={{ gap: 12, cursor: 'pointer', borderColor: source === k ? 'var(--copper)' : undefined, opacity: k === 'GOAL' && goals.length === 0 ? 0.5 : 1 }}>
              <input type="radio" name="rb-src" className="sr-only" checked={source === k} disabled={k === 'GOAL' && goals.length === 0} onChange={() => setSource(k)} />
              <I size={20} color="var(--copper-text)" />
              <span className="stack" style={{ gap: 2 }}><span className="small" style={{ fontWeight: 600 }}>{t}</span><span className="tiny muted">{k === 'GOAL' && goals.length === 0 ? L('No goal has money yet', 'مفيش هدف فيه فلوس') : sub}</span></span>
            </label>
          ))}
        </fieldset>
        {source === 'GOAL' && goals.length > 0 && (
          <div className="field"><label htmlFor="rb-goal">{L('Which goal?', 'أنهي هدف؟')}</label>
            <select id="rb-goal" className="input" value={goalId} onChange={(e) => setGoalId(e.target.value)}>
              {goals.map((g) => <option key={g.id} value={g.id}>{g.name} · {egp(g.savedAmount)}</option>)}
            </select>
            {selected && Number(amount) > Number(selected.savedAmount) && <p className="tiny warn">{L('More than this goal has.', 'أكتر من اللي في الهدف.')}</p>}
          </div>
        )}
        {source === 'OTHER' && (
          <div className="field"><label htmlFor="rb-note">{L('Where from? (optional)', 'منين؟ (اختياري)')}</label>
            <input id="rb-note" className="input" maxLength={40} value={note} onChange={(e) => setNote(e.target.value)} placeholder={L('Gift, bonus…', 'عيدية، شغل زيادة…')} /></div>
        )}
        {error && <p className="error-text" role="alert">{error}</p>}
        <button type="submit" className="btn primary block" disabled={busy || !(Number(amount) > 0)}>{L('Raise budget', 'زوّد الميزانية')}</button>
      </form>
    </div>
  );
}
