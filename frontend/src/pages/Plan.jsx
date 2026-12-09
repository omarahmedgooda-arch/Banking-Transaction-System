import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Download, MessageCircle, Sparkles } from 'lucide-react';
import { get, post } from '../api';
import { CatIcon, money, useCatName } from '../coach';
import { ErrorCard, Skeleton, TopBar } from '../components/ui';
import { usePrefs } from '../prefs';

const INCOME_KEY = 'ershein.income';
const readIncome = () => { try { return localStorage.getItem(INCOME_KEY) || ''; } catch { return ''; } };

/** "خطتي": next month's money plan built from the customer's real numbers. Downloadable as PDF. */
export default function Plan() {
  const { ar, update } = usePrefs();
  useEffect(() => { update({ planSeen: true }); }, [update]);
  const t = (a, e) => (ar ? a : e);
  const catName = useCatName();
  const [income, setIncome] = useState(readIncome());
  const [typed, setTyped] = useState(readIncome());
  const [plan, setPlan] = useState(null);
  const [error, setError] = useState(null);
  const [aiNote, setAiNote] = useState('');

  const load = async (inc) => {
    setError(null);
    try {
      const p = await get(`/api/coach/plan${inc ? `?income=${encodeURIComponent(inc)}` : ''}`);
      setPlan(p);
      return p;
    } catch (e) { setError(e); return null; }
  };

  useEffect(() => {
    load(income).then(async (p) => {
      if (!p) return;
      try {
        const ai = await get('/api/coach/ai');
        if (!ai.enabled) return;
        const facts = `دخلي ${p.income ?? 'مش معروف'}، متوسط صرفي ${p.averageSpend}، الخطة: أصرف ${p.planSpend} وأحوّش ${p.planSave}. `
          + `أكبر بنود: ${p.rows.slice(0, 4).map((r) => `${r.category.nameAr} ${r.average}`).join('، ')}.`;
        const r = await post('/api/coach/chat', { messages: [{ role: 'user', text: `${facts} قولي في 3 سطور بالمصري إزاي ألتزم بالخطة دي الشهر الجاي.` }] });
        setAiNote(r.reply || '');
      } catch { /* AI is optional */ }
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [income]);

  const saveIncome = (e) => {
    e.preventDefault();
    const v = String(typed).replace(/[^\d.]/g, '');
    try { localStorage.setItem(INCOME_KEY, v); } catch { /* private mode */ }
    setIncome(v);
  };

  const monthName = plan ? new Date(`${plan.month}-01`).toLocaleDateString(ar ? 'ar-EG-u-nu-latn' : 'en-GB', { month: 'long', year: 'numeric' }) : '';

  return (
    <main className="page narrow">
      <div className="no-print"><TopBar title={t('خطتي الشهرية', 'My monthly plan')} /></div>
      <form className="card stack no-print" onSubmit={saveIncome}>
        <label htmlFor="income" className="small" style={{ fontWeight: 600 }}>{t('دخلك في الشهر (المرتب وأي دخل تاني)', 'Your monthly income (salary and anything else)')}</label>
        <div className="row" style={{ gap: 8 }}>
          <input id="income" className="input num" inputMode="decimal" dir="ltr" placeholder="15000" value={typed}
            onChange={(e) => setTyped(e.target.value)} style={{ flex: 1 }} />
          <button className="btn primary">{t('احسب', 'Update')}</button>
        </div>
        <p className="tiny muted">{t('بيتحفظ على جهازك بس، ومحدش بيشوفه غيرك.', 'Saved on this device only.')}</p>
      </form>

      {!plan && !error && <Skeleton height={420} />}
      {error && <ErrorCard error={error} onRetry={() => load(income)} />}
      {plan && (
        <>
          <article className="card stack printable plan-doc" data-testid="plan">
            <div className="between">
              <div>
                <p className="tiny muted">{t('خطة قرشين لشهر', 'Ershein plan for')}</p>
                <h1 style={{ margin: 0 }}>{monthName}</h1>
              </div>
              <div className="stack" style={{ alignItems: 'center', gap: 0 }}>
                <span className="num" style={{ fontSize: 28, fontWeight: 800, color: plan.score >= 70 ? 'var(--ok)' : plan.score >= 45 ? 'var(--warn)' : 'var(--bad)' }}>{plan.score}</span>
                <span className="tiny muted">/ 100</span>
              </div>
            </div>
            <p style={{ fontWeight: 600 }}>{plan.headline}</p>

            <div className="desk-2" style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
              {[
                [t('الدخل', 'Income'), plan.income != null ? money(plan.income) : '—'],
                [t('متوسط صرفك دلوقتي', 'You spend now'), money(plan.averageSpend)],
                [t('هتصرف بالخطة', 'Plan spending'), money(plan.planSpend)],
                [t('هتحوّش', 'You save'), money(plan.planSave)],
                [t('مصروف الأسبوع', 'Per week'), money(plan.weekly)],
                [t('مصروف اليوم', 'Per day'), money(plan.daily)],
              ].map(([k, v]) => (
                <div key={k} className="card tight" style={{ background: 'var(--card)' }}>
                  <p className="tiny muted">{k}</p><p className="num" style={{ fontWeight: 700, fontSize: 18 }}>{v}</p>
                </div>
              ))}
            </div>

            <h2>{t('هتعمل إيه', 'What to do')}</h2>
            <ol className="stack small" style={{ paddingInlineStart: 20, margin: 0, gap: 6 }}>
              {plan.steps.map((s) => <li key={s}>{s}</li>)}
            </ol>

            {aiNote && (
              <div className="alert small no-print" style={{ background: 'var(--card)' }}>
                <Sparkles size={16} color="var(--copper)" />
                <p className="small" dir="auto">{aiNote}</p>
              </div>
            )}

            <h2>{t('الميزانية بالبند', 'Budget by category')}</h2>
            {plan.rows.length === 0 ? <p className="small muted">{t('سجّل مصاريف الأول علشان أعملك الجدول.', 'Log some expenses first so I can build this table.')}</p> : (
              <table>
                <thead><tr><th>{t('البند', 'Category')}</th><th>{t('دلوقتي', 'Now')}</th><th>{t('الخطة', 'Plan')}</th><th>{t('توفير', 'Save')}</th></tr></thead>
                <tbody>
                  {plan.rows.map((r) => (
                    <tr key={r.category.id}>
                      <td><span className="row" style={{ gap: 6 }}><span className="no-print"><CatIcon category={r.category} size={26} /></span>{catName(r.category)}{r.category.essential ? '' : ' *'}</span></td>
                      <td className="num">{money(r.average)}</td>
                      <td className="num" style={{ fontWeight: 600 }}>{money(r.suggested)}</td>
                      <td className="num" style={{ color: 'var(--ok)' }}>{Number(r.change) > 0 ? money(r.change) : '—'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
            <p className="tiny muted">{t('* مش أساسي: قللناه الربع. الأساسي قللناه 5% بس (تسوّق أذكى).', '* Not essential: cut by a quarter. Essentials trimmed 5% (shop smarter).')}</p>

            {plan.goals.length > 0 && (
              <>
                <h2>{t('أهدافك', 'Your goals')}</h2>
                {plan.goals.map((g) => (
                  <div key={g.id} className="between small" style={{ padding: '6px 0', borderBottom: '1px solid var(--border)' }}>
                    <span dir="auto">{g.name}</span>
                    <span className="num">{money(g.perMonth)} {t('في الشهر', '/ month')} · {g.months} {t('شهر', 'mo')} {g.onTrack ? '✅' : '⚠️'}</span>
                  </div>
                ))}
              </>
            )}
            <Seasons t={t} />
            <p className="tiny muted">{t(`مبنية على ${plan.monthsOfData} شهر من مصاريفك. من غير قروض ولا فوايد.`, `Built from ${plan.monthsOfData} month(s) of your spending. No loans, no interest.`)}</p>
          </article>

          <div className="row no-print" style={{ gap: 8 }}>
            <button type="button" className="btn primary" style={{ flex: 1 }} onClick={() => window.print()} data-testid="plan-pdf"><Download size={18} /> {t('نزّلها PDF', 'Download PDF')}</button>
            <Link to="/chat" className="btn" style={{ flex: 1 }}><MessageCircle size={18} /> {t('اسأل قرشين', 'Ask Ershein')}</Link>
          </div>
        </>
      )}
    </main>
  );
}

// Egyptian money seasons (Islamic dates are approximate: they depend on the moon sighting).
const SEASONS = [
  { key: 'ramadan', date: '2027-02-08', ar: 'رمضان', en: 'Ramadan', cost: 4000 },
  { key: 'fitr', date: '2027-03-10', ar: 'عيد الفطر (هدوم وعيديات)', en: 'Eid al-Fitr (clothes & eidiya)', cost: 3000 },
  { key: 'adha', date: '2027-05-16', ar: 'عيد الأضحى', en: 'Eid al-Adha', cost: 5000 },
  { key: 'summer', date: '2027-07-15', ar: 'المصيف', en: 'Summer trip', cost: 8000 },
  { key: 'school', date: '2027-09-20', ar: 'المدارس والجامعة', en: 'School & university', cost: 10000 },
];
const SEASON_KEY = 'ershein.seasons';

/** "Seasons": how much to put aside every month so Ramadan, Eid, summer and school never break the budget. */
function Seasons({ t }) {
  const [costs, setCosts] = useState(() => { try { return JSON.parse(localStorage.getItem(SEASON_KEY)) || {}; } catch { return {}; } });
  const today = new Date();
  const rows = SEASONS.map((s) => {
    const d = new Date(s.date);
    const months = Math.max(1, (d.getFullYear() - today.getFullYear()) * 12 + d.getMonth() - today.getMonth());
    const cost = Number(costs[s.key] ?? s.cost);
    return { ...s, months, cost, perMonth: Math.ceil(cost / months / 10) * 10 };
  }).filter((r) => new Date(r.date) > today);
  const total = rows.reduce((x, r) => x + r.perMonth, 0);
  const set = (k, v) => { const n = { ...costs, [k]: v.replace(/\D/g, '') }; setCosts(n); try { localStorage.setItem(SEASON_KEY, JSON.stringify(n)); } catch { /* private */ } };
  return (
    <>
      <h2>{t('مواسم السنة', 'Seasons ahead')}</h2>
      <p className="small muted">{t('جنّب كل شهر مبلغ صغير، والموسم ييجي وفلوسه جاهزة. عدّل التكلفة على قدّك.', 'Put a little aside every month so each season is already paid for. Edit the costs to fit you.')}</p>
      <table data-testid="seasons">
        <thead><tr><th>{t('الموسم', 'Season')}</th><th>{t('التكلفة', 'Cost')}</th><th>{t('في الشهر', 'Per month')}</th></tr></thead>
        <tbody>
          {rows.map((r) => (
            <tr key={r.key}>
              <td>{t(r.ar, r.en)} <span className="tiny muted">({r.months} {t('شهر', 'mo')})</span></td>
              <td><input className="input num no-print" inputMode="numeric" value={costs[r.key] ?? r.cost} onChange={(e) => set(r.key, e.target.value)} style={{ width: 90, padding: '4px 8px' }} /><span className="print-only num">{money(r.cost)}</span></td>
              <td className="num" style={{ fontWeight: 600 }}>{money(r.perMonth)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="small">{t('إجمالي اللي تجنّبه للمواسم:', 'Total to set aside for seasons:')} <b className="num">{money(total)}</b> {t('في الشهر', 'per month')}</p>
      <p className="tiny muted">{t('مواعيد رمضان والأعياد تقريبية حسب رؤية الهلال.', 'Ramadan and Eid dates are approximate (moon sighting).')}</p>
    </>
  );
}
