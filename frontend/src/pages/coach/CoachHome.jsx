import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import SmsSheet from '../../components/SmsSheet';
import { isNative, newBankSms, smsPermissionGranted } from '../../native';
import { ArrowLeftRight, Bell, HandCoins, Home, Scale, ClipboardList, Check, ChevronLeft, ChevronRight, CircleHelp, FileText, Landmark, MessageSquareText, Plus, ShieldCheck, Target, X, CreditCard } from 'lucide-react';
import Tour from '../../components/Tour';
import { get } from '../../api';
import { useAuth } from '../../auth';
import { CatIcon, money, useCatName, useQuickAdd } from '../../coach';
import { ErrorCard, Skeleton, useLoader } from '../../components/ui';
import { usePrefs } from '../../prefs';
import { firstName } from '../../format';
import { EyeToggle, Hidden } from '../../components/Balance';
import RaiseBudget from '../../components/RaiseBudget';
import { VerdictSheet } from '../../components/Verdict';

export default function CoachHome() {
  const { user, unread } = useAuth();
  const { t, ar, prefs, update } = usePrefs();
  const [tour, setTour] = useState(false);
  const [raise, setRaise] = useState(false);
  const [verdict, setVerdict] = useState(false);
  const pin = useLoader(() => get('/api/me/pin'));
  const { show, version } = useQuickAdd();
  const navigate = useNavigate();
  const catName = useCatName();
  const ov = useLoader(() => get('/api/coach/overview'), [version]);
  const free = useLoader(() => get('/api/coach/today'), [version]);
  const prof = useLoader(() => get('/api/coach/profile'));
  const house = useLoader(() => get('/api/house'), [version]);
  const today = useLoader(() => get('/api/coach/expenses'), [version]);
  const accounts = useLoader(() => get('/api/accounts'));
  const goals = useLoader(() => get('/api/goals'));
  const Chev = ar ? ChevronLeft : ChevronRight;
  const [smsOpen, setSmsOpen] = useState(false);
  const [smsCount, setSmsCount] = useState(null);

  // Android app: quietly count new bank messages (only if SMS permission was already given).
  useEffect(() => {
    if (!isNative()) return;
    smsPermissionGranted().then((ok) => ok && newBankSms().then((m) => setSmsCount(m.length)).catch(() => {}));
  }, [version]);

  const h = Number(new Date().toLocaleString('en-US', { hour: 'numeric', hour12: false, timeZone: 'Africa/Cairo' }));
  const todayKey = new Date().toLocaleDateString('en-CA', { timeZone: 'Africa/Cairo' });
  const todays = (today.data || []).filter((e) => new Date(e.spentAt).toLocaleDateString('en-CA', { timeZone: 'Africa/Cairo' }) === todayKey);
  const todaySum = todays.reduce((s, e) => s + Number(e.amount), 0);
  const o = ov.data;
  const hasBudget = o && Number(o.budget) > 0;
  const nextGoal = (goals.data || []).filter((g) => g.status !== 'ACHIEVED').sort((a, b) => b.progress - a.progress)[0];
  // First visit: show the guided tour once.
  useEffect(() => {
    if (!prefs.tourDone && o) { const id = setTimeout(() => setTour(true), 500); return () => clearTimeout(id); }
    return undefined;
  }, [prefs.tourDone, o]);
  const endTour = () => { setTour(false); update({ tourDone: true }); };
  const L2 = (a, e) => (ar ? a : e);
  const starter = [
    { done: hasBudget, to: '/budget', label: L2('حط ميزانية الشهر', 'Set this month’s budget') },
    { done: !!o?.categories?.length, onClick: () => show(), label: L2('سجّل أول مصروف', 'Log your first expense') },
    { done: (goals.data || []).length > 0, to: '/goals', label: L2('اعمل هدف تحوّش له', 'Create a savings goal') },
    { done: (accounts.data || []).length > 0, to: '/accounts', label: L2('افتح حساب', 'Open an account') },
    { done: !!pin.data?.set, to: '/profile?pin=1', label: L2('اعمل الرقم السري للتحويل', 'Create your transfer PIN') },
    { done: !!prefs.planSeen, to: '/plan', label: L2('شوف خطتك الشهرية', 'See your monthly plan') },
  ];
  const starterDone = starter.filter((x) => x.done).length;
  const showStarter = !prefs.starterHidden && starterDone < starter.length && ov.data && goals.data && accounts.data && pin.data;
  const totalBalance = (accounts.data || []).reduce((s, a) => s + Number(a.availableBalance), 0);

  return (
    <main className="page">
      {verdict && <VerdictSheet onClose={() => setVerdict(false)} />}
      {raise && <RaiseBudget left={o?.left} onClose={() => setRaise(false)} onDone={() => { setRaise(false); ov.reload(); }} />}
      <div className="between">
        <span className="brand-word">قِرشين<small>ERSHEIN</small></span>
        <div className="row" style={{ gap: 8 }}>
          <button type="button" className="icon-btn" aria-label={L2('جولة سريعة', 'Quick tour')} onClick={() => setTour(true)} data-testid="tour-btn">
            <CircleHelp size={20} />
          </button>
          <button type="button" className="icon-btn" aria-label={`${t('notifications')}${unread ? ` (${unread})` : ''}`} onClick={() => navigate('/notifications')}>
            <Bell size={20} />{unread > 0 && <span className="dot" />}
          </button>
          <button type="button" className="icon-btn" aria-label={t('settings')} onClick={() => navigate('/settings')}
            style={{ background: 'var(--primary)', color: 'var(--on-primary)', fontWeight: 700, borderColor: 'var(--primary)' }}>
            {(user?.fullName || '?').trim()[0]}
          </button>
        </div>
      </div>

      {user?.phoneUnverified && (
        <Link to="/security" className="alert warn small" style={{ display: 'block', textDecoration: 'none' }} data-testid="phone-unverified-banner">
          {L2('رقم موبايلك لسه مش مؤكد. أكّده من تليجرام علشان تقدر تسحب من الـ ATM برقم موبايلك.',
            'Your mobile number is not confirmed yet. Confirm it on Telegram to withdraw at the ATM with your number.')}
        </Link>
      )}

      <div className="desk-2">
        <div className="stack-lg">
          <section className="card navy stack" style={{ gap: 12 }} data-testid="hero-balance" aria-label={L2('الرصيد المتاح', 'Available balance')}>
            <div className="between">
              <span className="small muted">{L2(`${h < 12 ? 'صباح الخير' : 'مساء الخير'} يا ${firstName(user?.fullName)} · الرصيد المتاح`, `${h < 12 ? 'Good morning' : 'Good evening'}, ${firstName(user?.fullName)} · Available`)}</span>
              <EyeToggle size={18} className="icon-btn sm" style={{ background: 'rgba(255,255,255,.08)', borderColor: 'transparent', color: 'var(--hero-text)' }} />
            </div>
            <div className="row" style={{ alignItems: 'baseline', gap: 8, direction: 'ltr', justifyContent: 'flex-end' }}>
              <span className="muted" style={{ fontWeight: 600 }}>EGP</span>
              {accounts.data ? <Hidden className="big-amount num" value={totalBalance} format={money} /> : <span className="big-amount">…</span>}
            </div>
            <div className="row" style={{ gap: 8, flexWrap: 'wrap' }}>
              {(accounts.data || []).map((a) => <Link key={a.id} to="/accounts" className="chip-dark num">{a.type === 'CURRENT' ? L2('جاري', 'Current') : L2('توفير', 'Savings')} {a.maskedNumber}</Link>)}
              {accounts.data && accounts.data.length === 0 && <Link to="/profile?open=1" className="chip-dark">{L2('افتح أول حساب', 'Open your first account')}</Link>}
            </div>
          </section>

          <nav className="hero-actions" data-tour="actions" aria-label={L2('اختصارات', 'Shortcuts')}>
            <Link to="/transfer" className="main"><ArrowLeftRight size={22} />{L2('تحويل', 'Transfer')}</Link>
            <Link to="/card"><CreditCard size={22} />{L2('كارتي', 'My card')}</Link>
            <Link to="/move/deposit"><Plus size={22} />{L2('إيداع', 'Add money')}</Link>
            <Link to="/life"><HandCoins size={22} />{L2('جمعيتي', 'Gam\'eya')}</Link>
          </nav>

          {ov.loading && !o && <Skeleton height={90} />}
          {ov.error && <ErrorCard error={ov.error} onRetry={ov.reload} />}
          {o && (hasBudget ? (
            <section className="card tight stack" style={{ gap: 10 }} aria-label={t('leftThisMonth')} data-tour="budget" data-testid="budget-card">
              <div className="row" style={{ gap: 14 }}>
                {/* The ring shows what is LEFT, like the text beside it ("left 23,620 of 25,000" = 94%). */}
                <div className={`ring ${o.mood}`} style={{ '--p': Math.max(0, Math.min(100, Number(o.leftPercent))) }} role="progressbar"
                  aria-valuenow={Math.round(Math.max(0, Number(o.leftPercent)))} aria-valuemin={0} aria-valuemax={100} aria-label={L2('فاضل من الميزانية', 'Budget left')}>
                  <span className="num">{Math.round(Math.max(0, Number(o.leftPercent)))}%</span>
                </div>
                <div className="stack" style={{ gap: 2, flex: 1 }}>
                  <span style={{ fontWeight: 700 }}>{L2('ميزانية الشهر', 'This month\'s budget')}</span>
                  <span className="small muted">{L2('فاضل', 'Left')} <span className="num">{money(o.left)}</span> {L2('من', 'of')} <span className="num">{money(o.budget)}</span> · <span className="num">{o.daysLeft}</span> {t('daysLeft')}</span>
                </div>
                <Link to="/budget" className="small" style={{ fontWeight: 600 }}>{L2('التفاصيل', 'Details')}</Link>
              </div>
              {free.data?.hasBudget && (
                <div className="today-free" data-testid="today-free">
                  <div>
                    <span className="tiny muted">{L2('تقدر تصرف النهارده', 'Free to spend today')}</span>
                    <b className="num">{money(free.data.today)} <small>{L2('ج.م', 'EGP')}</small></b>
                  </div>
                  {Number(free.data.upcomingBills) > 0 && (
                    <span className="tiny muted">{L2('بعد ما حجزنا', 'after setting aside')} <span className="num">{money(free.data.upcomingBills)}</span> {L2('لفواتير جاية', 'for bills ahead')}</span>
                  )}
                </div>
              )}
              <button type="button" className="btn sm" style={{ alignSelf: 'flex-start' }} onClick={() => setVerdict(true)} data-testid="verdict-btn">
                <Scale size={16} />{L2('أقدر أصرف ده؟', 'Can I spend this?')}
              </button>
              {Number(o.leftPercent) <= 25 && (
                <button type="button" className="btn sm primary" style={{ alignSelf: 'flex-start' }} onClick={() => setRaise(true)} data-testid="raise-budget-btn">
                  {L2('الميزانية قرّبت تخلص؟ زوّدها', 'Running low? Raise it')}
                </button>
              )}
            </section>
          ) : (
            <section className="card stack" data-tour="budget">
              <h2>{t('setBudget')}</h2>
              <p className="small muted">{t('setBudgetHint')}</p>
              <button type="button" className="btn primary" onClick={() => navigate('/budget')}>{t('setBudget')}</button>
            </section>
          ))}


          {prof.data && !prof.data.answered && (
            <Link to="/setup?again=1" className="card tight between" style={{ color: 'var(--text)' }} data-testid="profile-ask">
              <div className="row">
                <span className="tx-icon"><ClipboardList size={20} color="var(--copper)" /></span>
                <div>
                  <p className="small" style={{ fontWeight: 700 }}>{L2('جاوب 5 أسئلة عن مصاريفك', 'Answer 5 questions about your money')}</p>
                  <p className="tiny muted">{L2('علشان المدرب يحكم على أرقامك الحقيقية', 'So your coach judges by your real numbers')}</p>
                </div>
              </div>
              <Chev size={18} color="var(--muted)" />
            </Link>
          )}

          {showStarter && (
            <section className="card stack starter" data-tour="starter" data-testid="starter">
              <div className="between">
                <h2 style={{ margin: 0 }}>{L2('ابدأ من هنا', 'Start here')} <span className="tiny muted num">{starterDone}/{starter.length}</span></h2>
                <button type="button" className="icon-btn" aria-label={L2('إخفاء', 'Hide')} onClick={() => update({ starterHidden: true })}><X size={16} /></button>
              </div>
              <div className="progress"><div style={{ width: `${(starterDone / starter.length) * 100}%` }} /></div>
              {starter.map((x) => {
                const inner = (<><span className={`tick${x.done ? ' done' : ''}`}>{x.done && <Check size={14} />}</span><p className="small" style={{ flex: 1 }}>{x.label}</p>{!x.done && <Chev size={16} color="var(--muted)" />}</>);
                return x.to
                  ? <Link key={x.label} to={x.to} className={`step${x.done ? ' done' : ''}`} onClick={() => x.to === '/plan' && update({ planSeen: true })}>{inner}</Link>
                  : <button key={x.label} type="button" className={`step${x.done ? ' done' : ''}`} style={{ background: 'none', border: 0, width: '100%', textAlign: 'start', cursor: 'pointer', font: 'inherit' }} onClick={x.onClick}>{inner}</button>;
              })}
            </section>
          )}

          {o && (
            <button type="button" className="coach" style={{ background: 'none', border: 0, padding: 0, textAlign: 'start', cursor: 'pointer' }} onClick={() => navigate('/chat')}>
              <img src="/ershein-coin.png" alt="" className="coin" />
              <div className="bubble stack" style={{ gap: 4 }}>
                <span className={`mood ${o.mood}`}>{t('ershein')} · {o.moodLabel}</span>
                <span dir="rtl">{o.message}</span>
              </div>
            </button>
          )}

          {isNative() && (
            <section className="card tight between">
              <div className="row">
                <span className="tx-icon"><MessageSquareText size={19} color="var(--copper)" /></span>
                <p className="small">{smsCount ? (ar ? `لقيت ${smsCount} رسايل بنك جديدة` : `${smsCount} new bank messages`) : (ar ? 'سجّل من رسايل البنك' : 'Log from bank SMS')}</p>
              </div>
              <button type="button" className="btn sm" onClick={() => setSmsOpen(true)}>{ar ? 'افتح' : 'Open'}</button>
            </section>
          )}
          {smsOpen && <SmsSheet onClose={() => setSmsOpen(false)} />}

          <section className="card tight between">
            <p className="small">{todays.length ? t('todaySome', todays.length, money(todaySum)) : t('todayNone')}</p>
            <button type="button" className="btn sm primary" onClick={() => show()}><Plus size={16} />{t('logNow')}</button>
          </section>
        </div>

        <div className="stack-lg">
          {o && o.categories?.length > 0 && (
            <section className="stack">
              <div className="section-title"><h2>{t('topSpending')}</h2><Link to="/expenses?tab=insights">{t('all')}</Link></div>
              <div className="card list">
                {o.categories.slice(0, 4).map((c) => (
                  <Link key={c.category.id} to={`/expenses?cat=${c.category.id}`} className="tx">
                    <CatIcon category={c.category} />
                    <div className="tx-main">
                      <p className="tx-title">{catName(c.category)}</p>
                      <p className={`tiny ${c.category.essential ? 'good' : 'bad'}`}>{c.category.essential ? t('essential') : t('nonEssential')} · <span className="num">{Math.round(Number(c.percent))}%</span></p>
                    </div>
                    <p className="tx-amount">{money(c.total)}</p>
                  </Link>
                ))}
              </div>
            </section>
          )}
          {o && !o.categories?.length && (
            <section className="card stack" style={{ alignItems: 'center', textAlign: 'center' }}>
              <img src="/ershein-coin.png" alt="" className="coin" style={{ width: 56, height: 56 }} />
              <h2>{t('welcomeTitle')}</h2>
              <p className="small muted">{t('welcomeBody')}</p>
              <button type="button" className="btn primary" onClick={() => show()}>{t('firstExpense')}</button>
            </section>
          )}

          <Link to="/accounts" className="card tight between" style={{ color: 'var(--text)' }}>
            <div className="row">
              <span className="tx-icon"><Landmark size={20} color="var(--primary-text)" /></span>
              <div>
                <p className="small" style={{ fontWeight: 700 }}>{t('myAccounts')}</p>
                <p className="tiny muted row" style={{ gap: 4 }}><ShieldCheck size={13} color="var(--good)" /> Fraud Guard</p>
              </div>
            </div>
            <div className="row" style={{ gap: 6 }}>
              {accounts.data && <Hidden className="num" style={{ fontWeight: 700 }} value={totalBalance} format={money} />}
              <Chev size={18} color="var(--muted)" />
            </div>
          </Link>

          <Link to="/house" className="card tight between" style={{ color: 'var(--text)' }} data-testid="house-card">
            <div className="row">
              <span className="tx-icon"><Home size={20} color="var(--copper)" /></span>
              <div>
                <p className="small" style={{ fontWeight: 700 }}>{house.data?.inHousehold ? house.data.name : L2('مصاريف البيت', 'House spending')}</p>
                <p className="tiny muted">{house.data?.inHousehold
                  ? <>{L2('صرف البيت', 'Spent together')} <span className="num">{money(house.data.spent)}</span>{house.data.budget ? <> {L2('من', 'of')} <span className="num">{money(house.data.budget)}</span></> : null}</>
                  : L2('ضيف أهلك وتابعوا مع بعض', 'Add your family and track together')}</p>
              </div>
            </div>
            <Chev size={18} color="var(--muted)" />
          </Link>

          <Link to="/goals" className="card tight stack" style={{ color: 'var(--text)', gap: 8 }}>
            <div className="between">
              <div className="row">
                <span className="tx-icon"><Target size={20} color="var(--copper)" /></span>
                <div>
                  <p className="tiny muted">{t('nearestGoal')}</p>
                  <p className="small" style={{ fontWeight: 700 }}>{nextGoal ? nextGoal.name : t('noGoal')}</p>
                </div>
              </div>
              {nextGoal && <span className="num copper" style={{ fontWeight: 700 }}>{nextGoal.progress}%</span>}
            </div>
            {nextGoal && <div className="progress"><div style={{ width: `${nextGoal.progress}%` }} /></div>}
          </Link>
        </div>
      </div>
      {tour && <Tour onDone={endTour} />}
    </main>
  );
}
