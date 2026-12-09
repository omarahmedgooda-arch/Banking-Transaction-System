import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Bell, Check, Home, Target, Users, Wallet } from 'lucide-react';
import { get, post, put } from '../../api';
import { money } from '../../coach';
import { savePushPrefs } from '../../push';
import { askNotifications } from './Settings';
import { enableLocalReminders, isNative } from '../../native';
import { usePrefs } from '../../prefs';

const BILLS = [
  { key: 'rent', ar: 'إيجار', en: 'Rent', code: 'rent', shared: true },
  { key: 'net', ar: 'نت وموبايل', en: 'Internet & phone', code: 'bills', shared: true },
  { key: 'utilities', ar: 'كهربا ومية وغاز', en: 'Electricity, water, gas', code: 'bills', shared: true },
  { key: 'school', ar: 'مدارس ودروس', en: 'School & tutoring', code: 'education', shared: true },
  { key: 'transport', ar: 'اشتراك مواصلات', en: 'Transport pass', code: 'transport', shared: false },
  { key: 'subs', ar: 'اشتراكات (جيم، نتفليكس…)', en: 'Subscriptions (gym, Netflix…)', code: 'subscriptions', shared: false },
];
const GOALS = [
  ['emergency', 'فلوس طوارئ', 'An emergency fund'], ['marriage', 'جواز', 'Getting married'], ['car', 'عربية', 'A car'],
  ['trip', 'سفرية', 'A trip'], ['phone', 'موبايل أو لابتوب', 'A phone or laptop'], ['debt', 'أسدّ دين', 'Paying off a debt'],
];
const digits = (v) => v.replace(/[٠-٩]/g, (d) => '٠١٢٣٤٥٦٧٨٩'.indexOf(d)).replace(/[^\d]/g, '').slice(0, 7);

/**
 * First-run questions: who you live with, income and payday, fixed bills, your goal; then a suggested budget,
 * an invitation to share with the family, and the daily reminder. Everything can be skipped and changed later.
 */
export default function Setup() {
  const { update, prefs, ar } = usePrefs();
  const L = (e, a) => (ar ? a : e);
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const again = params.get('again') === '1';
  const [step, setStep] = useState(0);
  const [living, setLiving] = useState(null);
  const [dependents, setDependents] = useState(0);
  const [income, setIncome] = useState('');
  const [payday, setPayday] = useState(1);
  const [bills, setBills] = useState({});
  const [goal, setGoal] = useState(null);
  const [budget, setBudget] = useState('');
  const [time, setTime] = useState('21:00');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [hasBills, setHasBills] = useState(false);
  // Answering again: start from the saved answers. Bills already saved are managed in Settings.
  useEffect(() => {
    get('/api/coach/profile').then((p) => {
      if (!p.answered) return;
      setLiving(p.living || null);
      setDependents(p.dependents || 0);
      if (p.income) setIncome(String(Math.round(Number(p.income))));
      setPayday(p.payday || 1);
      setHasBills((p.bills || []).length > 0);
    }).catch(() => {});
  }, []);
  const family = living && living !== 'ALONE';
  const steps = ['living', 'income', ...(hasBills ? [] : ['bills']), 'goal', 'budget', ...(family ? ['house'] : []), ...(again ? [] : ['reminder'])];
  const at = steps[step];

  const finish = () => {
    update((p) => ({ setupDone: true, reminder: { ...p.reminder, time } }));
    navigate('/', { replace: true });
  };
  const next = () => { setError(''); if (step + 1 < steps.length) setStep(step + 1); else finish(); };

  const saveProfile = async () => {
    setBusy(true);
    setError('');
    try {
      const list = BILLS.filter((b) => Number(bills[b.key]) > 0).map((b) => ({
        name: ar ? b.ar : b.en, amount: bills[b.key], categoryCode: b.code, day: payday, shared: b.shared && family,
      }));
      const g = GOALS.find((x) => x[0] === goal);
      const r = await put('/api/coach/profile', {
        income: income || null, payday, living: living || 'ALONE', dependents, goal: g ? (ar ? g[1] : g[2]) : null, bills: list,
      });
      if (r.suggestedBudget && !budget) setBudget(String(Math.round(Number(r.suggestedBudget))));
      next();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  const saveBudget = async () => {
    if (Number(budget) > 0) {
      setBusy(true);
      try { await put('/api/coach/budget', { amount: budget }); } catch { /* can set later */ }
      setBusy(false);
    }
    next();
  };

  const Choice = ({ on, onClick, children }) => (
    <button type="button" className={`choice${on ? ' on' : ''}`} aria-pressed={on} onClick={onClick}>{children}{on && <Check size={16} />}</button>
  );

  return (
    <div className="auth setup">
      <div className="between">
        <div className="dots">{steps.map((s, i) => <i key={s} className={i === step ? 'on' : ''} />)}</div>
        <button type="button" className="link-btn" onClick={at === 'goal' ? saveProfile : next}>{L('Skip', 'تخطّي')}</button>
      </div>

      {at === 'living' && (
        <div className="stack-lg">
          <span className="tx-icon big"><Users size={30} color="var(--copper)" /></span>
          <h1>{L('Who do you spend on?', 'بتصرف على مين؟')}</h1>
          <p className="small muted">{L('A few quick questions so your coach knows your real situation. You can change any answer later.', 'كام سؤال سريع علشان المدرب يفهم ظروفك الحقيقية. تقدر تغيّر أي إجابة بعدين.')}</p>
          <div className="stack" style={{ gap: 8 }}>
            {[['ALONE', 'عايش لوحدي', 'I live alone'], ['FAMILY', 'متجوز / عندي أسرة', 'Married / my own family'],
              ['PARENTS', 'عايش مع أهلي', 'With my parents'], ['SHARED', 'ساكن مع صحابي', 'With flatmates']].map(([k, a, e]) => (
              <Choice key={k} on={living === k} onClick={() => setLiving(k)}>{L(e, a)}</Choice>
            ))}
          </div>
          {living === 'FAMILY' && (
            <div className="between card tight">
              <span className="small" style={{ fontWeight: 600 }}>{L('People you spend on', 'بتصرف على كام فرد')}</span>
              <div className="row" style={{ gap: 6 }}>
                <button type="button" className="icon-btn sm" onClick={() => setDependents(Math.max(0, dependents - 1))}>−</button>
                <b className="num" style={{ minWidth: 24, textAlign: 'center' }}>{dependents}</b>
                <button type="button" className="icon-btn sm" onClick={() => setDependents(Math.min(20, dependents + 1))}>+</button>
              </div>
            </div>
          )}
          <button type="button" className="btn primary block" disabled={!living} onClick={next}>{L('Next', 'التالي')}</button>
        </div>
      )}

      {at === 'income' && (
        <div className="stack-lg">
          <span className="tx-icon big"><Wallet size={30} color="var(--copper)" /></span>
          <h1>{L('Your monthly income', 'دخلك في الشهر كام تقريبًا؟')}</h1>
          <p className="small muted">{L('Salary plus anything regular. It stays private and only shapes your advice.', 'المرتب وأي دخل ثابت. بيفضل سرّي، وبيتستخدم بس علشان النصيحة تبقى مظبوطة.')}</p>
          <input className="input amount" inputMode="numeric" placeholder="0" value={income} onChange={(e) => setIncome(digits(e.target.value))} aria-label={L('Income', 'الدخل')} />
          <h3>{L('Which day do you get paid?', 'بتقبض يوم كام في الشهر؟')}</h3>
          <p className="tiny muted">{L('Your money month will run from payday to payday.', 'شهرك المالي هيبدأ من يوم القبض لحد القبض اللي بعده.')}</p>
          <div className="chips">
            {[1, 5, 10, 20, 25, 27].map((d) => <button key={d} type="button" className={`chip num${payday === d ? ' on' : ''}`} onClick={() => setPayday(d)}>{d}</button>)}
            <select className="input" style={{ width: 90, height: 40 }} value={payday} onChange={(e) => setPayday(Number(e.target.value))} aria-label={L('Payday', 'يوم القبض')}>
              {Array.from({ length: 28 }, (_, i) => i + 1).map((d) => <option key={d} value={d}>{d}</option>)}
            </select>
          </div>
          <button type="button" className="btn primary block" onClick={next}>{L('Next', 'التالي')}</button>
        </div>
      )}

      {at === 'bills' && (
        <div className="stack-lg">
          <span className="tx-icon big"><Home size={30} color="var(--copper)" /></span>
          <h1>{L('Fixed bills every month', 'فواتير ثابتة كل شهر')}</h1>
          <p className="small muted">{L('Write the ones you pay. They’ll log themselves on payday, and we’ll set them aside before telling you what’s free to spend.',
            'اكتب اللي بتدفعه. هيتسجلوا لوحدهم يوم القبض، وهنحجزهم قبل ما نقولك تقدر تصرف كام.')}</p>
          <div className="stack" style={{ gap: 8 }}>
            {BILLS.map((b) => (
              <label key={b.key} className="between card tight bill-row">
                <span className="small" style={{ fontWeight: 600 }}>{L(b.en, b.ar)}</span>
                <input className="input num" inputMode="numeric" placeholder="0" style={{ width: 120 }} value={bills[b.key] || ''}
                  onChange={(e) => setBills({ ...bills, [b.key]: digits(e.target.value) })} />
              </label>
            ))}
          </div>
          <button type="button" className="btn primary block" onClick={next}>{L('Next', 'التالي')}</button>
        </div>
      )}

      {at === 'goal' && (
        <div className="stack-lg">
          <span className="tx-icon big"><Target size={30} color="var(--copper)" /></span>
          <h1>{L('What are you saving for?', 'بتحوّش لإيه؟')}</h1>
          <div className="chips">
            {GOALS.map(([k, a, e]) => <button key={k} type="button" className={`chip${goal === k ? ' on' : ''}`} onClick={() => setGoal(goal === k ? null : k)}>{L(e, a)}</button>)}
          </div>
          {error && <p className="error-text" role="alert">{error}</p>}
          <button type="button" className="btn primary block" disabled={busy} onClick={saveProfile}>{L('Next', 'التالي')}</button>
        </div>
      )}

      {at === 'budget' && (
        <div className="stack-lg">
          <img src="/ershein-coin.png" alt="" className="coin" style={{ width: 64, height: 64 }} />
          <h1>{L('Your monthly budget', 'ميزانية الشهر')}</h1>
          <p className="small muted">{Number(income) > 0
            ? L(`Suggested: your income minus 10% to save. Change it if you like.`, 'المقترح: دخلك ناقص 10% تحويش. غيّره لو حابب.')
            : L('How much do you plan to spend this month, bills included?', 'ناوي تصرف كام الشهر ده، بالفواتير؟')}</p>
          <input className="input amount" inputMode="numeric" placeholder="0" value={budget} onChange={(e) => setBudget(digits(e.target.value))} aria-label={L('Budget', 'الميزانية')} />
          {!Number(income) && <div className="chips">{[5000, 9000, 15000].map((n) => <button key={n} type="button" className="chip num" onClick={() => setBudget(String(n))}>{money(n)}</button>)}</div>}
          <button type="button" className="btn primary block" disabled={busy} onClick={saveBudget}>{L('Next', 'التالي')}</button>
        </div>
      )}

      {at === 'house' && <HouseStep L={L} onNext={next} />}

      {at === 'reminder' && (
        <div className="stack-lg">
          <span className="tx-icon big"><Bell size={30} color="var(--copper)" /></span>
          <h1>{L('Daily reminder', 'تذكير يومي')}</h1>
          <p className="small muted">{L('One reminder a day so you don’t forget to log. If you’ve logged already, it stays quiet.', 'تذكير واحد في اليوم علشان متنساش تسجّل. لو سجّلت قبلها مش هيوصلك.')}</p>
          <input type="time" className="input" value={time} onChange={(e) => setTime(e.target.value)} />
          <button type="button" className="btn primary block" onClick={async () => {
            const res = isNative() ? await enableLocalReminders({ ...prefs.reminder, time }).catch(() => 'denied') : await askNotifications();
            if (res === 'granted') savePushPrefs({ ...prefs.reminder, time }).catch(() => {});
            finish();
          }}>{L('Let’s go', 'يلا بينا')}</button>
        </div>
      )}
    </div>
  );
}

function HouseStep({ L, onNext }) {
  const [code, setCode] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const run = async (fn) => {
    setBusy(true);
    setError('');
    try { await fn(); onNext(); } catch (e) { setError(e.message); } finally { setBusy(false); }
  };
  return (
    <div className="stack-lg">
      <span className="tx-icon big"><Users size={30} color="var(--copper)" /></span>
      <h1>{L('Share the house spending?', 'تشارك مصاريف البيت؟')}</h1>
      <p className="small muted">{L('Everyone logs from their own phone and sees the house total. Your personal spending stays yours.',
        'كل واحد يسجّل من موبايله ويشوف مصاريف البيت كلها. مصاريفك الشخصية بتفضل ليك.')}</p>
      <button type="button" className="btn primary block" disabled={busy} onClick={() => run(() => post('/api/house', {}))}>{L('Start our house', 'اعمل بيتنا')}</button>
      <form className="row" onSubmit={(e) => { e.preventDefault(); run(() => post('/api/house/join', { code })); }}>
        <input className="input num" dir="ltr" maxLength={7} placeholder={L('Have a code?', 'معاك كود؟')} value={code}
          style={{ textTransform: 'uppercase', letterSpacing: 3 }} onChange={(e) => setCode(e.target.value.toUpperCase())} />
        <button className="btn" disabled={busy || code.length < 6}>{L('Join', 'ادخل')}</button>
      </form>
      {error && <p className="error-text" role="alert">{error}</p>}
      <button type="button" className="btn ghost block" onClick={onNext}>{L('Later', 'بعدين')}</button>
    </div>
  );
}
