import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { BarChart3, Bell, BellRing, ChevronLeft, ChevronRight, Download, KeyRound, Languages, LogOut, Moon, PiggyBank, Receipt, Send, Share, Target, Trash2, UserRound, Users, Wallet, CalendarDays, ClipboardList, Plus } from 'lucide-react';
import { canPromptInstall, enablePush, isIos, isStandalone, onInstallChange, permission, promptInstall, pushSupported, savePushPrefs, sendTestPush } from '../../push';
import { useToast } from '../../components/Toast';
import { enableLocalReminders, isNative, localRemindersGranted, scheduleLocalReminders, testLocalReminder } from '../../native';
import { del, get, post, put } from '../../api';
import { useAuth } from '../../auth';
import { money } from '../../coach';
import { TopBar, useLoader } from '../../components/ui';
import { usePrefs } from '../../prefs';

function Row({ icon: I, label, children, to }) {
  const { ar } = usePrefs();
  const Chev = ar ? ChevronLeft : ChevronRight;
  const inner = (
    <>
      <span className="tx-icon"><I size={19} color="var(--primary-text)" /></span>
      <span className="tx-main small" style={{ fontWeight: 600 }}>{label}</span>
      {children}
      {to && <Chev size={18} color="var(--muted)" />}
    </>
  );
  return to ? <Link to={to} className="tx">{inner}</Link> : <div className="tx" style={{ cursor: 'default' }}>{inner}</div>;
}

/** Asks for notification permission and subscribes this device. */
export async function askNotifications() {
  try {
    return await enablePush();
  } catch {
    return permission();
  }
}

export default function Settings() {
  const { t, prefs, update } = usePrefs();
  const { user, logout } = useAuth();
  const toast = useToast();
  const [perm, setPerm] = useState(permission);
  const [installable, setInstallable] = useState(canPromptInstall);
  const r = prefs.reminder;
  const setR = (patch) => update((p) => ({ reminder: { ...p.reminder, ...patch } }));
  const ar = prefs.lang === 'ar';
  const first = useRef(true);

  useEffect(() => onInstallChange(setInstallable), []);
  // In the Android app reminders are scheduled on the phone itself.
  useEffect(() => { if (isNative()) localRemindersGranted().then((g) => setPerm(g ? 'granted' : 'default')); }, []);
  // Save reminder settings on the server (it sends the reminders), a moment after the last change.
  useEffect(() => {
    if (first.current) { first.current = false; return undefined; }
    const id = setTimeout(() => {
      savePushPrefs(r).catch((e) => toast(e.message, 'bad'));
      if (isNative() && perm === 'granted') scheduleLocalReminders(r).catch(() => {});
    }, 600);
    return () => clearTimeout(id);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [r]);

  const test = async () => {
    if (isNative()) { await testLocalReminder(); return; }
    try {
      const { sent } = await sendTestPush();
      toast(sent ? (ar ? 'بعتنا إشعار تجربة' : 'Test notification sent') : (ar ? 'مفيش جهاز مفعّل عليه الإشعارات' : 'No device has notifications on'), sent ? 'ok' : 'bad');
    } catch (e) { toast(e.message, 'bad'); }
  };

  return (
    <main className="page narrow">
      <TopBar title={t('settings')} />
      <section className="card row">
        <span className="icon-btn" style={{ background: 'var(--primary)', color: 'var(--on-primary)', borderColor: 'var(--primary)', fontWeight: 700 }}>{(user?.fullName || '?')[0]}</span>
        <div className="tx-main"><p style={{ fontWeight: 700 }}>{user?.fullName}</p><p className="tiny muted num" style={{ textAlign: 'start' }}>@{user?.username}</p></div>
      </section>

      <section className="card list">
        <Row icon={Languages} label={t('language')}>
          <div className="seg" style={{ width: 150 }}>
            <button type="button" className={prefs.lang === 'ar' ? 'on' : ''} onClick={() => update({ lang: 'ar' })}>عربي</button>
            <button type="button" className={prefs.lang === 'en' ? 'on' : ''} onClick={() => update({ lang: 'en' })}>English</button>
          </div>
        </Row>
        <div className="tx" style={{ flexDirection: 'column', alignItems: 'stretch', cursor: 'default' }}>
          <div className="row"><span className="tx-icon"><Moon size={19} color="var(--primary-text)" /></span><span className="small" style={{ fontWeight: 600 }}>{t('theme')}</span></div>
          <div className="seg">
            {['system', 'light', 'dark'].map((k) => (
              <button key={k} type="button" className={prefs.theme === k ? 'on' : ''} onClick={() => update({ theme: k })}>
                {t(k === 'system' ? 'themeSystem' : k === 'light' ? 'themeLight' : 'themeDark')}
              </button>
            ))}
          </div>
        </div>
      </section>

      <MoneySettings ar={ar} />

      {!isNative() && !isStandalone() && (installable || isIos()) && (
        <section className="card row">
          <span className="tx-icon"><Download size={19} color="var(--copper)" /></span>
          <div className="tx-main">
            <p className="small" style={{ fontWeight: 700 }}>{ar ? 'سطّب قرشين على موبايلك' : 'Install Ershein'}</p>
            <p className="tiny muted">
              {installable ? (ar ? 'يفتح زي أي تطبيق، من غير المتصفح.' : 'Opens like an app, without the browser.')
                : (ar ? 'في Safari دوس زرار المشاركة، وبعدين «أضف إلى الشاشة الرئيسية».' : 'In Safari tap Share, then “Add to Home Screen”.')}
            </p>
          </div>
          {installable ? <button type="button" className="btn sm primary" onClick={promptInstall}>{ar ? 'سطّب' : 'Install'}</button>
            : <Share size={20} color="var(--muted)" />}
        </section>
      )}

      <h2>{t('reminders')}</h2>
      <section className="card list">
        {perm !== 'granted' && (
          <div className="tx" style={{ cursor: 'default' }}>
            <span className="tx-icon"><Bell size={19} color="var(--copper)" /></span>
            <span className="tx-main small">
              {perm === 'denied' ? t('notifDenied')
                : !pushSupported() && !isNative() ? (isIos() && !isStandalone() ? (ar ? 'على الآيفون: سطّب التطبيق الأول، وبعدين فعّل الإشعارات من جوه.' : 'On iPhone, install the app first, then turn on notifications inside it.') : (ar ? 'المتصفح ده مش بيدعم الإشعارات.' : 'This browser does not support notifications.'))
                  : t('enableNotif')}
            </span>
            {perm === 'default' && (pushSupported() || isNative()) && (
              <button type="button" className="btn sm primary" onClick={async () => {
                const res = isNative() ? await enableLocalReminders(r) : await askNotifications();
                setPerm(res);
                if (res === 'granted') savePushPrefs(r).catch(() => {});
              }}>{t('enableNotif')}</button>
            )}
          </div>
        )}
        {perm === 'granted' && (
          <div className="tx" style={{ cursor: 'default' }}>
            <span className="tx-icon"><BellRing size={19} color="var(--good)" /></span>
            <span className="tx-main small" style={{ fontWeight: 600 }}>{ar ? 'الإشعارات شغالة على الجهاز ده' : 'Notifications are on for this device'}</span>
            <button type="button" className="btn sm" onClick={test}>{ar ? 'جرّب' : 'Test'}</button>
          </div>
        )}
        <Toggle label={t('dailyReminder')} on={r.daily} set={(v) => setR({ daily: v })}>
          <input type="time" className="input" style={{ width: 128, height: 40 }} value={r.time} onChange={(e) => setR({ time: e.target.value })} disabled={!r.daily} aria-label="time" />
        </Toggle>
        <Toggle label={t('weeklySummary')} on={r.weekly} set={(v) => setR({ weekly: v })}>
          <select className="input" style={{ width: 110, height: 40, paddingInline: 8 }} value={r.weeklyDay || 'fri'} disabled={!r.weekly}
            onChange={(e) => setR({ weeklyDay: e.target.value })} aria-label="day">
            {[['sat', 'السبت', 'Sat'], ['sun', 'الحد', 'Sun'], ['mon', 'الاتنين', 'Mon'], ['tue', 'التلات', 'Tue'], ['wed', 'الأربع', 'Wed'], ['thu', 'الخميس', 'Thu'], ['fri', 'الجمعة', 'Fri']]
              .map(([v, a, e]) => <option key={v} value={v}>{ar ? a : e}</option>)}
          </select>
        </Toggle>
        <Toggle label={t('budgetAlerts')} on={r.budget} set={(v) => setR({ budget: v })} />
        <Toggle label={t('goalNudges')} on={r.goals} set={(v) => setR({ goals: v })} />
        <Toggle label={ar ? 'أقساط الجمعية' : "Gam'eya instalments"} on={r.gameya !== false} set={(v) => setR({ gameya: v })} />
        <Toggle label={ar ? 'مواعيد الديون' : 'Debt due dates'} on={r.debt !== false} set={(v) => setR({ debt: v })} />
        <div className="tx" style={{ cursor: 'default' }}>
          <span className="tx-main small" style={{ fontWeight: 600 }}>{t('quietHours')}</span>
          <span className="tiny muted">{t('from')}</span>
          <input type="time" className="input" style={{ width: 116, height: 40, paddingInline: 8 }} value={r.quietFrom} onChange={(e) => setR({ quietFrom: e.target.value })} aria-label="quiet from" />
          <span className="tiny muted">{t('to')}</span>
          <input type="time" className="input" style={{ width: 116, height: 40, paddingInline: 8 }} value={r.quietTo} onChange={(e) => setR({ quietTo: e.target.value })} aria-label="quiet to" />
        </div>
        <Link to="/security" className="tx" data-testid="reminders-telegram">
          <span className="tx-icon"><Send size={19} color="var(--copper)" /></span>
          <span className="tx-main small">{ar ? 'التذكيرات دي توصلك كمان على تليجرام لو ربطته من صفحة الأمان.' : 'These reminders reach Telegram too once you link it on the Security page.'}</span>
        </Link>
      </section>

      <section className="card list">
        <Row icon={Wallet} label={t('budget')} to="/budget" />
        <Row icon={BarChart3} label={t('insights')} to="/expenses?tab=insights" />
        <Row icon={Target} label={t('goals')} to="/goals" />
        <Row icon={PiggyBank} label={t('zakat')} to="/zakat" />
        <Row icon={Receipt} label={t('myAccounts')} to="/accounts" />
      </section>

      <section className="card list">
        <Row icon={UserRound} label={t('account')} to="/profile" />
        <Row icon={KeyRound} label={prefs.lang === 'ar' ? 'تغيير الباسورد' : 'Change password'} to="/change-password" />
        <button type="button" className="tx" onClick={logout}>
          <span className="tx-icon"><LogOut size={19} color="var(--danger)" /></span>
          <span className="tx-main small bad" style={{ fontWeight: 600 }}>{t('logout')}</span>
        </button>
      </section>
    </main>
  );
}

function Toggle({ label, on, set, children }) {
  return (
    <div className="tx" style={{ cursor: 'default' }}>
      <span className="tx-main small" style={{ fontWeight: 600 }}>{label}</span>
      {children}
      <button type="button" role="switch" aria-checked={on} aria-label={label} className={`switch${on ? ' on' : ''}`} onClick={() => set(!on)} />
    </div>
  );
}

/** Payday, fixed monthly bills, the first-run questions again, and the house. */
function MoneySettings({ ar }) {
  const L = (e, a) => (ar ? a : e);
  const toast = useToast();
  const prof = useLoader(() => get('/api/coach/profile'));
  const house = useLoader(() => get('/api/house'));
  const [adding, setAdding] = useState(false);
  const [bill, setBill] = useState({ name: '', amount: '', day: 1, shared: false });
  const p = prof.data;
  const setPayday = async (d) => { try { await put('/api/coach/payday', { payday: d }); prof.reload(); toast(L('Payday saved', 'يوم القبض اتحفظ'), 'ok'); } catch (e) { toast(e.message, 'bad'); } };
  const addBill = async (e) => {
    e.preventDefault();
    try {
      await post('/api/coach/bills', { ...bill, categoryCode: 'bills' });
      setBill({ name: '', amount: '', day: p?.payday || 1, shared: false });
      setAdding(false);
      prof.reload();
    } catch (err) { toast(err.message, 'bad'); }
  };
  return (
    <section className="card list" aria-label={L('My money', 'فلوسي')}>
      <Row icon={ClipboardList} label={p?.answered ? L('My money questions', 'أسئلة فلوسي') : L('Answer 5 quick questions', 'جاوب 5 أسئلة سريعة')} to="/setup?again=1" />
      <Row icon={Users} label={house.data?.inHousehold ? `${L('House', 'البيت')}: ${house.data.name}` : L('Share with family', 'شارك مصاريف البيت')} to="/house" />
      <Row icon={CalendarDays} label={L('Payday (month starts)', 'يوم القبض (بداية الشهر)')}>
        <select className="input" style={{ width: 80, height: 40 }} value={p?.payday || 1} onChange={(e) => setPayday(Number(e.target.value))} aria-label={L('Payday', 'يوم القبض')}>
          {Array.from({ length: 28 }, (_, i) => i + 1).map((d) => <option key={d} value={d}>{d}</option>)}
        </select>
      </Row>
      <div className="tx" style={{ flexDirection: 'column', alignItems: 'stretch', cursor: 'default', gap: 8 }}>
        <div className="between">
          <div className="row"><span className="tx-icon"><Receipt size={19} color="var(--primary-text)" /></span><span className="small" style={{ fontWeight: 600 }}>{L('Fixed monthly bills', 'فواتير ثابتة كل شهر')}</span></div>
          <button type="button" className="icon-btn sm" aria-label={L('Add bill', 'ضيف فاتورة')} onClick={() => { setBill((b) => ({ ...b, day: p?.payday || 1 })); setAdding(!adding); }}><Plus size={16} /></button>
        </div>
        {(p?.bills || []).map((b) => (
          <div key={b.id} className="between small">
            <span>{b.name} · <span className="num">{money(b.amount)}</span> · {L('day', 'يوم')} <span className="num">{b.day}</span>{b.shared ? L(' · house', ' · للبيت') : ''}</span>
            <button type="button" className="icon-btn sm" aria-label={L('Delete', 'امسح')} onClick={async () => { try { await del(`/api/coach/bills/${b.id}`); prof.reload(); } catch (e) { toast(e.message, 'bad'); } }}><Trash2 size={15} /></button>
          </div>
        ))}
        {p && !p.bills?.length && !adding && <p className="tiny muted">{L('Rent, internet, school… they log themselves on their day.', 'إيجار، نت، مدارس… بيتسجلوا لوحدهم في يومهم.')}</p>}
        {adding && (
          <form className="stack" style={{ gap: 6 }} onSubmit={addBill}>
            <input className="input" dir="auto" maxLength={40} placeholder={L('Name (rent, internet…)', 'الاسم (إيجار، نت…)')} value={bill.name} onChange={(e) => setBill({ ...bill, name: e.target.value })} />
            <div className="row" style={{ gap: 6 }}>
              <input className="input num" inputMode="numeric" placeholder={L('Amount', 'المبلغ')} value={bill.amount} onChange={(e) => /^\d{0,7}$/.test(e.target.value) && setBill({ ...bill, amount: e.target.value })} />
              <select className="input" style={{ width: 90 }} value={bill.day} onChange={(e) => setBill({ ...bill, day: Number(e.target.value) })} aria-label={L('Day', 'اليوم')}>
                {Array.from({ length: 28 }, (_, i) => i + 1).map((d) => <option key={d} value={d}>{d}</option>)}
              </select>
            </div>
            {house.data?.inHousehold && (
              <label className="row small" style={{ gap: 8 }}><input type="checkbox" checked={bill.shared} onChange={(e) => setBill({ ...bill, shared: e.target.checked })} />{L('For the house', 'للبيت')}</label>
            )}
            <button className="btn primary sm">{L('Add', 'ضيف')}</button>
          </form>
        )}
      </div>
    </section>
  );
}
