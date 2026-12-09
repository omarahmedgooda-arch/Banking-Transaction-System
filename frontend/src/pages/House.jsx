import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { Check, Copy, Home, LogOut, Plus, Share2, ShoppingBasket, Trash2, UserMinus, Users } from 'lucide-react';
import { del, get, post, put } from '../api';
import { CatIcon, dayLabel, money, useQuickAdd } from '../coach';
import { ErrorCard, Skeleton, TopBar, useLoader } from '../components/ui';
import { useToast } from '../components/Toast';
import { usePrefs } from '../prefs';

/** "البيت": the family's shared month — who spent what, the house budget, and one shopping list for everyone. */
export default function House() {
  const { ar } = usePrefs();
  const L = (e, a) => (ar ? a : e);
  const { version } = useQuickAdd();
  const [params, setParams] = useSearchParams();
  const house = useLoader(() => get('/api/house'), [version]);
  const tab = params.get('tab') === 'list' ? 'list' : 'month';
  const h = house.data;

  return (
    <main className="page narrow">
      <TopBar title={L('The house', 'البيت')} />
      {house.loading && !h && <Skeleton height={160} />}
      {house.error && <ErrorCard error={house.error} onRetry={house.reload} />}
      {h && !h.inHousehold && <StartHouse code={params.get('code')} onDone={house.reload} />}
      {h && h.inHousehold && (
        <>
          <div className="seg" role="tablist">
            <button type="button" role="tab" aria-selected={tab === 'month'} className={tab === 'month' ? 'on' : ''} onClick={() => setParams({}, { replace: true })}><Home size={15} />{L('This month', 'الشهر ده')}</button>
            <button type="button" role="tab" aria-selected={tab === 'list'} className={tab === 'list' ? 'on' : ''} onClick={() => setParams({ tab: 'list' }, { replace: true })}><ShoppingBasket size={15} />{L('Shopping list', 'قائمة المشتريات')}</button>
          </div>
          {tab === 'month' ? <HouseMonth h={h} reload={house.reload} /> : <Shopping />}
        </>
      )}
    </main>
  );
}

function StartHouse({ code: initial, onDone }) {
  const { ar } = usePrefs();
  const L = (e, a) => (ar ? a : e);
  const [name, setName] = useState('');
  const [code, setCode] = useState(initial || '');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const run = async (fn) => {
    setError('');
    setBusy(true);
    try { await fn(); onDone(); } catch (e) { setError(e.message); } finally { setBusy(false); }
  };
  return (
    <div className="stack-lg">
      <section className="card stack" style={{ alignItems: 'center', textAlign: 'center' }}>
        <span className="tx-icon" style={{ width: 64, height: 64, borderRadius: 22 }}><Users size={30} color="var(--copper)" /></span>
        <h2>{L('Track the house together', 'مصاريف البيت مع بعض')}</h2>
        <p className="small muted">{L('Everyone logs from their own phone. You choose which expenses are for the house; your personal ones stay private.',
          'كل واحد بيسجّل من موبايله، وإنت بتختار أنهي مصروف للبيت. المصاريف الشخصية بتفضل ليك لوحدك.')}</p>
      </section>
      <section className="card stack">
        <h3>{L('Join with a code', 'ادخل بكود')}</h3>
        <form className="row" onSubmit={(e) => { e.preventDefault(); run(() => post('/api/house/join', { code })); }}>
          <input className="input num" dir="ltr" maxLength={7} placeholder="ABC234" value={code} style={{ textTransform: 'uppercase', letterSpacing: 3 }}
            onChange={(e) => setCode(e.target.value.toUpperCase())} aria-label={L('House code', 'كود البيت')} />
          <button className="btn primary" disabled={busy || code.replace(/\s|-/g, '').length !== 6}>{L('Join', 'ادخل')}</button>
        </form>
      </section>
      <section className="card stack">
        <h3>{L('Or start a house', 'أو اعمل بيت جديد')}</h3>
        <form className="row" onSubmit={(e) => { e.preventDefault(); run(() => post('/api/house', { name: name.trim() || null })); }}>
          <input className="input" dir="auto" maxLength={30} placeholder={L('Our house', 'بيتنا')} value={name} onChange={(e) => setName(e.target.value)} />
          <button className="btn" disabled={busy}><Plus size={16} />{L('Create', 'اعمل')}</button>
        </form>
      </section>
      {error && <p className="error-text" role="alert">{error}</p>}
    </div>
  );
}

function HouseMonth({ h, reload }) {
  const { ar, lang, t } = usePrefs();
  const L = (e, a) => (ar ? a : e);
  const toast = useToast();
  const { show } = useQuickAdd();
  const [budget, setBudget] = useState('');
  const [editBudget, setEditBudget] = useState(false);
  const link = `${window.location.origin}/house?code=${h.code}`;
  const invite = L(`Join our house on Ershein to track home spending together. Code: ${h.code}\n${link}`,
    `ادخل بيتنا على قِرشين علشان نتابع مصاريف البيت مع بعض. الكود: ${h.code}\n${link}`);
  const share = async () => {
    if (navigator.share) { try { await navigator.share({ text: invite }); return; } catch { /* cancelled */ } }
    window.open(`https://wa.me/?text=${encodeURIComponent(invite)}`, '_blank', 'noopener');
  };
  const copy = async () => { try { await navigator.clipboard.writeText(h.code); toast(L('Code copied', 'الكود اتنسخ'), 'ok'); } catch { /* ignore */ } };
  const saveBudget = async (e) => {
    e.preventDefault();
    try { await put('/api/house/budget', { amount: budget }); setEditBudget(false); reload(); } catch (err) { toast(err.message, 'bad'); }
  };
  const pct = h.budget ? Math.max(0, Math.min(100, (Number(h.left) / Number(h.budget)) * 100)) : null;

  return (
    <div className="stack-lg">
      <section className="card navy stack" style={{ gap: 10 }}>
        <div className="between">
          <span style={{ fontWeight: 800 }}>{h.name}</span>
          <span className="small muted"><span className="num">{h.members.length}</span> {L('members', 'أفراد')}</span>
        </div>
        <div className="row" style={{ alignItems: 'baseline', gap: 8 }}>
          <span className="big-amount num">{money(h.spent)}</span><span className="muted">{L('EGP spent together', 'ج.م صرف البيت')}</span>
        </div>
        {h.budget ? (
          <>
            <div className="progress"><div style={{ width: `${100 - pct}%` }} /></div>
            <p className="small muted">{L('Left', 'فاضل')} <span className="num">{money(h.left)}</span> {L('of', 'من')} <span className="num">{money(h.budget)}</span> · <span className="num">{h.daysLeft}</span> {t('daysLeft')}</p>
          </>
        ) : null}
        {editBudget ? (
          <form className="row" onSubmit={saveBudget}>
            <input className="input num" inputMode="decimal" autoFocus value={budget} placeholder="0" onChange={(e) => /^\d{0,7}$/.test(e.target.value) && setBudget(e.target.value)} aria-label={L('House budget', 'ميزانية البيت')} />
            <button className="btn primary">{L('Save', 'احفظ')}</button>
          </form>
        ) : (
          <button type="button" className="btn sm" style={{ alignSelf: 'flex-start' }} onClick={() => { setBudget(h.budget ? String(Math.round(Number(h.budget))) : ''); setEditBudget(true); }}>
            {h.budget ? L('Change house budget', 'غيّر ميزانية البيت') : L('Set a house budget', 'حط ميزانية للبيت')}
          </button>
        )}
      </section>

      <section className="stack">
        <div className="section-title"><h2>{L('Who spent what', 'مين صرف كام')}</h2></div>
        <div className="card list">
          {h.members.map((m) => (
            <div key={m.userId} className="tx" style={{ cursor: 'default' }}>
              <span className="tx-icon" style={{ fontWeight: 800 }}>{(m.name || '?')[0]}</span>
              <div className="tx-main"><p className="tx-title">{m.name}{m.me ? L(' (you)', ' (إنت)') : ''}</p></div>
              <p className="tx-amount">{money(m.spent)}</p>
              {h.isOwner && !m.me && (
                <button type="button" className="icon-btn sm" aria-label={L('Remove', 'شيله')} onClick={async () => { try { await del(`/api/house/members/${m.userId}`); reload(); } catch (e) { toast(e.message, 'bad'); } }}><UserMinus size={16} /></button>
              )}
            </div>
          ))}
        </div>
        <div className="grid-2">
          <button type="button" className="btn primary" onClick={share}><Share2 size={17} />{L('Invite family', 'اعزم أهلك')}</button>
          <button type="button" className="btn" onClick={copy}><Copy size={16} /><span className="num" dir="ltr" style={{ letterSpacing: 2 }}>{h.code}</span></button>
        </div>
      </section>

      {h.categories.length > 0 && (
        <section className="stack">
          <div className="section-title"><h2>{L('Where it went', 'راحت فين')}</h2></div>
          <div className="card list">
            {h.categories.slice(0, 6).map((c) => (
              <div key={c.code} className="tx" style={{ cursor: 'default' }}>
                <CatIcon category={c} />
                <div className="tx-main"><p className="tx-title">{ar ? c.nameAr : c.nameEn}</p></div>
                <p className="tx-amount">{money(c.total)}</p>
              </div>
            ))}
          </div>
        </section>
      )}

      <section className="stack">
        <div className="section-title"><h2>{L('Latest for the house', 'آخر مصاريف البيت')}</h2></div>
        {h.recent.length === 0 ? (
          <div className="card stack" style={{ alignItems: 'center', textAlign: 'center' }}>
            <p className="small muted">{L('Nothing yet. When you log, switch on “For the house”.', 'لسه مفيش. لما تسجّل مصروف، اختار «للبيت».')}</p>
            <button type="button" className="btn primary" onClick={() => show()}><Plus size={16} />{L('Log one', 'سجّل مصروف')}</button>
          </div>
        ) : (
          <div className="card list">
            {h.recent.map((e) => (
              <div key={e.id} className="tx" style={{ cursor: 'default' }}>
                <CatIcon category={{ icon: e.icon, color: e.color }} />
                <div className="tx-main">
                  <p className="tx-title">{e.note || (ar ? e.categoryAr : e.categoryEn)}</p>
                  <p className="tiny muted">{e.byMe ? L('You', 'إنت') : e.by} · {dayLabel(e.spentAt, t, lang)}</p>
                </div>
                <p className="tx-amount">{money(e.amount)}</p>
              </div>
            ))}
          </div>
        )}
      </section>

      <button type="button" className="btn ghost block bad" onClick={async () => {
        // eslint-disable-next-line no-alert
        if (!window.confirm(L('Leave this house? Your past shared expenses stay in your own list.', 'تخرج من البيت؟ مصاريفك القديمة هتفضل في قايمتك.'))) return;
        try { await post('/api/house/leave'); reload(); } catch (e) { toast(e.message, 'bad'); }
      }}><LogOut size={16} />{L('Leave house', 'اخرج من البيت')}</button>
    </div>
  );
}

function Shopping() {
  const { ar } = usePrefs();
  const L = (e, a) => (ar ? a : e);
  const list = useLoader(() => get('/api/house/shopping'));
  const [text, setText] = useState('');
  const [items, setItems] = useState(null);
  const shown = items || list.data || [];
  const run = async (p) => { try { setItems(await p); } catch { /* ignore */ } };
  return (
    <div className="stack">
      <form className="row" onSubmit={(e) => { e.preventDefault(); if (text.trim()) { run(post('/api/house/shopping', { text })); setText(''); } }}>
        <input className="input" dir="auto" maxLength={60} placeholder={L('Add an item: milk, bread…', 'ضيف حاجة: لبن، عيش…')} value={text} onChange={(e) => setText(e.target.value)} />
        <button className="icon-btn" aria-label={L('Add', 'ضيف')} disabled={!text.trim()}><Plus size={18} /></button>
      </form>
      {list.loading && !items && <Skeleton height={120} />}
      {shown.length === 0 && !list.loading && <p className="small muted" style={{ textAlign: 'center' }}>{L('The list is empty.', 'القائمة فاضية.')}</p>}
      <div className="card list">
        {shown.map((it) => (
          <div key={it.id} className={`tx buy-item${it.bought ? ' done' : ''}`}>
            <button type="button" className={`tick${it.bought ? ' done' : ''}`} aria-pressed={it.bought} aria-label={it.text}
              onClick={() => run(post(`/api/house/shopping/${it.id}/toggle`))}>{it.bought && <Check size={14} />}</button>
            <div className="tx-main">
              <p className="tx-title">{it.text}</p>
              <p className="tiny muted">{it.bought ? L(`Bought by ${it.boughtBy}`, `اشتراه ${it.boughtBy}`) : L(`Added by ${it.addedBy}`, `ضافه ${it.addedBy}`)}</p>
            </div>
            <button type="button" className="icon-btn sm" aria-label={L('Delete', 'امسح')} onClick={() => run(del(`/api/house/shopping/${it.id}`))}><Trash2 size={15} /></button>
          </div>
        ))}
      </div>
    </div>
  );
}
