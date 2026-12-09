import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { HandCoins, Share2, Trash2, Users } from 'lucide-react';
import { del, get, post } from '../api';
import { ErrorCard, Sheet, Skeleton, TopBar, useLoader } from '../components/ui';
import { useToast } from '../components/Toast';
import { egp } from '../format';
import { useL } from '../prefs';

const monthName = (ym, ar) => new Date(`${ym}-01`).toLocaleDateString(ar ? 'ar-EG-u-nu-latn' : 'en-GB', { month: 'long', year: 'numeric' });
const thisMonth = () => new Date().toLocaleDateString('en-CA', { timeZone: 'Africa/Cairo' }).slice(0, 7);

/** "التزاماتي": gam'eyas, debts between people and bill splits — with reminders, and never any interest. */
export default function Life() {
  const L = useL();
  const ar = L('en', 'ar') === 'ar';
  const [params, setParams] = useSearchParams();
  const tab = params.get('tab') || 'gameya';
  const setTab = (t) => setParams({ tab: t }, { replace: true });
  return (
    <main className="page narrow">
      <TopBar title={L('My commitments', 'التزاماتي')} />
      <div className="seg" role="tablist">
        {[['gameya', L("Gam'eya", 'الجمعيات')], ['debts', L('Debts', 'الديون')], ['split', L('Split a bill', 'قسّم فاتورة')]].map(([k, label]) => (
          <button key={k} type="button" role="tab" aria-selected={tab === k} className={tab === k ? 'on' : ''} onClick={() => setTab(k)}>{label}</button>
        ))}
      </div>
      {tab === 'gameya' && <Gameyas ar={ar} />}
      {tab === 'debts' && <Debts />}
      {tab === 'split' && <Splits />}
      <p className="tiny muted" style={{ textAlign: 'center' }}>{L('We remind you the day before and on the day. No interest, ever.', 'هنفكّرك قبلها بيوم وفي يومها. ومن غير أي فوايد خالص.')}</p>
    </main>
  );
}

function Gameyas({ ar }) {
  const L = useL();
  const toast = useToast();
  const list = useLoader(() => get('/api/life/gameyas'));
  const [open, setOpen] = useState(false);
  const [f, setF] = useState({ name: '', monthly: '', members: '10', myTurn: '1', startMonth: thisMonth(), payDay: '1', organizer: '' });
  const [error, setError] = useState('');

  const save = async (e) => {
    e.preventDefault();
    try {
      await post('/api/life/gameyas', { ...f, members: Number(f.members), myTurn: Number(f.myTurn), payDay: Number(f.payDay) });
      setOpen(false); list.reload(); toast(L("Gam'eya added", 'الجمعية اتضافت'));
    } catch (err) { setError(err.message); }
  };

  return (
    <section className="stack" data-testid="gameyas">
      {list.loading && <Skeleton height={120} />}
      {list.error && <ErrorCard error={list.error} onRetry={list.reload} />}
      {list.data?.length === 0 && <p className="small muted">{L("Track your gam'eya: when to pay and when you receive the pot.", 'تابع جمعيتك: تدفع إمتى وتقبض إمتى.')}</p>}
      {list.data?.map((g) => (
        <div key={g.id} className="card stack" style={{ gap: 6 }}>
          <div className="between"><h3 style={{ margin: 0 }}><Users size={16} /> {g.name}</h3>
            <button type="button" className="icon-btn" aria-label={L('Delete', 'امسح')} onClick={async () => { await del(`/api/life/gameyas/${g.id}`); list.reload(); }}><Trash2 size={16} /></button></div>
          <div className="between small"><span className="muted">{L('Monthly', 'القسط الشهري')}</span><span className="num">{egp(g.monthly)}</span></div>
          <div className="between small"><span className="muted">{L('You receive', 'هتقبض')}</span><span className="num" style={{ fontWeight: 700 }}>{egp(g.pot)} · {monthName(g.receiveMonth, ar)} {g.received ? '✅' : ''}</span></div>
          <div className="between small"><span className="muted">{L('Next payment', 'القسط الجاي')}</span><span className="num">{g.nextPayment || L('Finished', 'خلصت')}</span></div>
          <div className="progress"><div style={{ width: `${(g.monthsPaid / g.members) * 100}%` }} /></div>
          <p className="tiny muted">{g.monthsPaid}/{g.members} {L('months', 'شهر')} {g.organizer ? `· ${L('organizer', 'المسؤول')}: ${g.organizer}` : ''}</p>
        </div>
      ))}
      <button type="button" className="btn primary" onClick={() => { setError(''); setOpen(true); }}>{L("Add a gam'eya", 'ضيف جمعية')}</button>
      {open && (
        <Sheet title={L("New gam'eya", 'جمعية جديدة')} onClose={() => setOpen(false)}>
          <form className="stack" onSubmit={save}>
            {error && <p className="error-text">{error}</p>}
            <input id="gm-name" className="input" placeholder={L("Name (e.g. Work gam'eya)", 'الاسم (مثلًا جمعية الشغل)')} value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} />
            <div className="row" style={{ gap: 8 }}>
              <input id="gm-monthly" className="input num" inputMode="decimal" placeholder={L('Monthly amount', 'القسط')} value={f.monthly} onChange={(e) => setF({ ...f, monthly: e.target.value })} />
              <input id="gm-members" className="input num" inputMode="numeric" placeholder={L('Members', 'عدد الأعضاء')} value={f.members} onChange={(e) => setF({ ...f, members: e.target.value })} />
            </div>
            <div className="row" style={{ gap: 8 }}>
              <label className="field" style={{ flex: 1 }}><span className="tiny muted">{L('My turn', 'دوري')}</span><input id="gm-turn" className="input num" inputMode="numeric" value={f.myTurn} onChange={(e) => setF({ ...f, myTurn: e.target.value })} /></label>
              <label className="field" style={{ flex: 1 }}><span className="tiny muted">{L('Pay day', 'يوم الدفع')}</span><input id="gm-day" className="input num" inputMode="numeric" value={f.payDay} onChange={(e) => setF({ ...f, payDay: e.target.value })} /></label>
              <label className="field" style={{ flex: 1.4 }}><span className="tiny muted">{L('First month', 'أول شهر')}</span><input id="gm-start" className="input" type="month" value={f.startMonth} onChange={(e) => setF({ ...f, startMonth: e.target.value })} /></label>
            </div>
            <input id="gm-org" className="input" placeholder={L('Organizer (optional)', 'المسؤول عنها (اختياري)')} value={f.organizer} onChange={(e) => setF({ ...f, organizer: e.target.value })} />
            <button className="btn primary block">{L('Save', 'احفظ')}</button>
          </form>
        </Sheet>
      )}
    </section>
  );
}

function Debts() {
  const L = useL();
  const toast = useToast();
  const list = useLoader(() => get('/api/life/debts'));
  const [open, setOpen] = useState(false);
  const [f, setF] = useState({ direction: 'I_OWE', person: '', amount: '', dueDate: '', note: '' });
  const [error, setError] = useState('');
  const open$ = (list.data || []).filter((d) => d.status === 'OPEN');
  const iOwe = open$.filter((d) => d.direction === 'I_OWE').reduce((s, d) => s + Number(d.left), 0);
  const owed = open$.filter((d) => d.direction === 'OWED_TO_ME').reduce((s, d) => s + Number(d.left), 0);

  const save = async (e) => {
    e.preventDefault();
    try { await post('/api/life/debts', f); setOpen(false); list.reload(); toast(L('Saved', 'اتحفظ')); } catch (err) { setError(err.message); }
  };
  const pay = async (d) => {
    const v = window.prompt(L(`How much was paid? (left ${egp(d.left)})`, `اتدفع كام؟ (الباقي ${egp(d.left)})`), String(d.left));
    if (!v) return;
    try { await post(`/api/life/debts/${d.id}/pay`, { amount: v }); list.reload(); } catch (err) { toast(err.message, 'bad'); }
  };

  return (
    <section className="stack" data-testid="debts">
      <div className="row" style={{ gap: 8 }}>
        <div className="card tight" style={{ flex: 1 }}><p className="tiny muted">{L('I owe', 'عليّا')}</p><p className="num bad" style={{ fontWeight: 700 }}>{egp(iOwe)}</p></div>
        <div className="card tight" style={{ flex: 1 }}><p className="tiny muted">{L('Owed to me', 'ليّا')}</p><p className="num good" style={{ fontWeight: 700 }}>{egp(owed)}</p></div>
      </div>
      {list.loading && <Skeleton height={120} />}
      {list.error && <ErrorCard error={list.error} onRetry={list.reload} />}
      {list.data?.map((d) => (
        <div key={d.id} className="card tight between" style={{ opacity: d.status === 'SETTLED' ? 0.55 : 1 }}>
          <div>
            <p className="small" style={{ fontWeight: 700 }}>{d.direction === 'I_OWE' ? L(`I owe ${d.person}`, `عليّا لـ ${d.person}`) : L(`${d.person} owes me`, `ليّا عند ${d.person}`)}</p>
            <p className="tiny muted">{d.dueDate ? `${L('due', 'ميعاده')} ${d.dueDate}` : L('no date', 'من غير ميعاد')} {d.overdue && <span className="badge bad">{L('late', 'متأخر')}</span>} {d.note || ''}</p>
          </div>
          <div className="row" style={{ gap: 6 }}>
            <span className="num" style={{ fontWeight: 700 }}>{egp(d.left)}</span>
            {d.status === 'OPEN' && <button type="button" className="btn sm" onClick={() => pay(d)}>{L('Paid', 'اتدفع')}</button>}
            <button type="button" className="icon-btn" aria-label={L('Delete', 'امسح')} onClick={async () => { await del(`/api/life/debts/${d.id}`); list.reload(); }}><Trash2 size={15} /></button>
          </div>
        </div>
      ))}
      <button type="button" className="btn primary" onClick={() => { setError(''); setOpen(true); }}><HandCoins size={16} /> {L('Add a debt', 'ضيف دين')}</button>
      {open && (
        <Sheet title={L('New debt', 'دين جديد')} onClose={() => setOpen(false)}>
          <form className="stack" onSubmit={save}>
            {error && <p className="error-text">{error}</p>}
            <div className="seg">
              <button type="button" className={f.direction === 'I_OWE' ? 'on' : ''} onClick={() => setF({ ...f, direction: 'I_OWE' })}>{L('I owe', 'عليّا')}</button>
              <button type="button" className={f.direction === 'OWED_TO_ME' ? 'on' : ''} onClick={() => setF({ ...f, direction: 'OWED_TO_ME' })}>{L('Owed to me', 'ليّا')}</button>
            </div>
            <input id="debt-person" className="input" placeholder={L('Who?', 'مين؟')} value={f.person} onChange={(e) => setF({ ...f, person: e.target.value })} />
            <input id="debt-amount" className="input num" inputMode="decimal" placeholder={L('Amount', 'المبلغ')} value={f.amount} onChange={(e) => setF({ ...f, amount: e.target.value })} />
            <label className="field"><span className="tiny muted">{L('Due date (optional)', 'الميعاد (اختياري)')}</span><input id="debt-due" className="input" type="date" value={f.dueDate} onChange={(e) => setF({ ...f, dueDate: e.target.value })} /></label>
            <input id="debt-note" className="input" placeholder={L('Note (optional)', 'ملاحظة (اختياري)')} value={f.note} onChange={(e) => setF({ ...f, note: e.target.value })} />
            <button className="btn primary block">{L('Save', 'احفظ')}</button>
          </form>
        </Sheet>
      )}
    </section>
  );
}

function Splits() {
  const L = useL();
  const toast = useToast();
  const list = useLoader(() => get('/api/life/splits'));
  const [f, setF] = useState({ title: '', total: '', includeMe: true, people: [{ name: '', username: '' }] });
  const [error, setError] = useState('');
  const heads = f.people.filter((p) => p.name.trim()).length + (f.includeMe ? 1 : 0);
  const share = heads > 0 && Number(f.total) > 0 ? Math.ceil((Number(f.total) / heads) * 100) / 100 : 0;

  const save = async (e) => {
    e.preventDefault();
    setError('');
    try {
      await post('/api/life/splits', { ...f, people: f.people.filter((p) => p.name.trim()) });
      setF({ title: '', total: '', includeMe: true, people: [{ name: '', username: '' }] });
      list.reload(); toast(L('Split saved. Ershein users got a request.', 'اتقسمت. اللي على قرشين وصلهم طلب.'));
    } catch (err) { setError(err.message); }
  };

  const shareText = (s) => `${s.title}: ${s.shares.map((x) => `${x.name} ${egp(x.amount)}`).join('، ')} — قرشين`;

  return (
    <section className="stack" data-testid="splits">
      <form className="card stack" onSubmit={save}>
        {error && <p className="error-text">{error}</p>}
        <input id="split-title" className="input" placeholder={L('What for? (e.g. Dinner)', 'على إيه؟ (مثلًا عشا)')} value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} />
        <input id="split-total" className="input num" inputMode="decimal" placeholder={L('Total bill', 'إجمالي الفاتورة')} value={f.total} onChange={(e) => setF({ ...f, total: e.target.value })} />
        {f.people.map((p, i) => (
          <div key={i} className="row" style={{ gap: 6 }}>
            <input className="input" placeholder={L('Name', 'الاسم')} value={p.name} onChange={(e) => setF({ ...f, people: f.people.map((x, j) => (j === i ? { ...x, name: e.target.value } : x)) })} />
            <input className="input" dir="ltr" placeholder={L('@username (optional)', '@اسم المستخدم (اختياري)')} value={p.username} onChange={(e) => setF({ ...f, people: f.people.map((x, j) => (j === i ? { ...x, username: e.target.value } : x)) })} />
          </div>
        ))}
        <button type="button" className="link-btn small" onClick={() => setF({ ...f, people: [...f.people, { name: '', username: '' }] })}>+ {L('Add person', 'ضيف شخص')}</button>
        <label className="row small" style={{ gap: 8 }}><input type="checkbox" checked={f.includeMe} onChange={(e) => setF({ ...f, includeMe: e.target.checked })} /> {L('Include my share', 'احسب نصيبي معاهم')}</label>
        {share > 0 && <p className="small">{L('Each pays', 'كل واحد عليه')} <b className="num">{egp(share)}</b></p>}
        <button className="btn primary block">{L('Split', 'قسّم')}</button>
      </form>
      {list.data?.map((s) => (
        <div key={s.id} className="card stack" style={{ gap: 6 }}>
          <div className="between"><h3 style={{ margin: 0 }}>{s.title}</h3><span className="num">{egp(s.total)}</span></div>
          {s.shares.map((x) => (
            <label key={x.id} className="between small" style={{ cursor: 'pointer' }}>
              <span>{x.name} {x.username && <span className="muted" dir="ltr">@{x.username}</span>}</span>
              <span className="row" style={{ gap: 6 }}><span className="num">{egp(x.amount)}</span>
                <input type="checkbox" checked={x.paid} onChange={async (e) => { await post(`/api/life/shares/${x.id}/paid`, { paid: e.target.checked }); list.reload(); }} aria-label={L('Paid', 'دفع')} /></span>
            </label>
          ))}
          <button type="button" className="btn sm" onClick={() => (navigator.share ? navigator.share({ text: shareText(s) }).catch(() => {}) : navigator.clipboard?.writeText(shareText(s)).then(() => toast(L('Copied', 'اتنسخ'))))}>
            <Share2 size={14} /> {L('Send to the group (WhatsApp…)', 'ابعتها للجروب (واتساب…)')}</button>
        </div>
      ))}
      <Link to="/transfer" className="tiny muted" style={{ textAlign: 'center' }}>{L('Someone asked you to pay? Transfer → Username.', 'حد طلب منك؟ تحويل ← اسم المستخدم.')}</Link>
    </section>
  );
}
