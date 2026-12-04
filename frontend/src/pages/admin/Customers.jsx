import { useEffect, useState } from 'react';
import { get, post } from '../../api';
import Icon from '../../components/Icon';
import { useToast } from '../../components/Toast';
import { ErrorCard, Skeleton } from '../../components/ui';
import { egp, typeLabel } from '../../format';
import { useL } from '../../prefs';

export default function Customers() {
  const L = useL();
  const toast = useToast();
  const [q, setQ] = useState('');
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);
  const [open, setOpen] = useState(null);

  const load = (query = q) => get(`/api/admin/customers?q=${encodeURIComponent(query)}`).then(setData).catch(setError);

  useEffect(() => {
    const t = setTimeout(() => load(q), 250);
    return () => clearTimeout(t);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [q]);

  const [msg, setMsg] = useState({ id: null, title: '', message: '' });
  const act = async (path, message, body) => {
    try {
      await post(path, body);
      toast(message);
      load();
    } catch (err) {
      toast(err.message, 'bad');
    }
  };

  return (
    <>
      <div className="between" style={{ flexWrap: 'wrap' }}>
        <h1>{L('Customers', 'العملاء')}</h1>
        <label className="row input" style={{ maxWidth: 320, height: 42, gap: 8 }}>
          <Icon name="search" size={16} color="var(--muted)" />
          <span className="sr-only">{L('Search customers', 'دوّر على عميل')}</span>
          <input type="search" placeholder={L('Name, username, phone or account', 'الاسم أو اسم المستخدم أو الموبايل أو الحساب')} value={q} onChange={(e) => setQ(e.target.value)}
            style={{ border: 0, background: 'transparent', color: 'var(--text)', outline: 'none', width: '100%', fontSize: 14, fontFamily: 'inherit' }} />
        </label>
      </div>
      {error && <ErrorCard error={error} />}
      {!data && !error && <Skeleton height={240} />}
      {data?.length === 0 && <p className="small muted">{L('No customers match.', 'مفيش عملاء بالبحث ده.')}</p>}
      <div className="stack">
        {data?.map((c) => (
          <section key={c.id} className="card stack" style={{ gap: 12 }}>
            <button type="button" className="between" onClick={() => setOpen(open === c.id ? null : c.id)}
              style={{ background: 'none', border: 0, color: 'var(--text)', padding: 0, cursor: 'pointer', textAlign: 'start' }} aria-expanded={open === c.id}>
              <div className="row">
                <div className="tx-icon" style={{ borderRadius: '50%', fontWeight: 600, fontSize: 13 }}>{c.fullName.split(' ').map((p) => p[0]).slice(0, 2).join('')}</div>
                <div>
                  <p style={{ fontWeight: 600 }}>{c.fullName}</p>
                  <p className="tiny muted">@{c.username} · {c.phone} · {c.accounts.length} {L(c.accounts.length === 1 ? 'account' : 'accounts', 'حساب')}</p>
                </div>
              </div>
              <div className="row" style={{ gap: 8 }}>
                {c.locked && <span className="badge bad"><Icon name="lock" size={12} />{L('Login locked', 'الدخول مقفول')}</span>}
                <Icon name="chevron" size={18} color="var(--muted)" style={{ transform: open === c.id ? 'rotate(90deg)' : undefined, transition: 'transform .15s' }} />
              </div>
            </button>
            {open === c.id && (
              <div className="stack">
                <hr className="divider" />
                {c.accounts.map((a) => (
                  <div key={a.id} className="inset between" style={{ flexWrap: 'wrap' }}>
                    <div>
                      <p style={{ fontWeight: 500 }}>{typeLabel[a.type]} <span className="num muted small">{a.accountNumber}</span></p>
                      <p className="tiny muted num">{L('Balance', 'الرصيد')} {egp(a.balance)}{Number(a.holdAmount) > 0 ? ` · ${L('held', 'محجوز')} ${egp(a.holdAmount)}` : ''}</p>
                    </div>
                    <div className="row" style={{ gap: 8 }}>
                      <span className={`badge ${a.status === 'ACTIVE' ? 'ok' : 'bad'}`}>{a.status === 'ACTIVE' ? L('Active', 'شغال') : L('Frozen', 'مجمّد')}</span>
                      {a.status === 'ACTIVE'
                        ? <button type="button" className="btn sm danger" onClick={() => act(`/api/admin/accounts/${a.id}/freeze`, L('Account frozen.', 'الحساب اتجمّد.'))}><Icon name="snow" size={14} />{L('Freeze', 'تجميد')}</button>
                        : <button type="button" className="btn sm" onClick={() => act(`/api/admin/accounts/${a.id}/unfreeze`, L('Account active again.', 'الحساب رجع يشتغل.'))}>{L('Unfreeze', 'فك التجميد')}</button>}
                    </div>
                  </div>
                ))}
                <div className="row" style={{ gap: 8 }}>
                  {c.locked
                    ? <button type="button" className="btn sm" onClick={() => act(`/api/admin/users/${c.id}/unlock`, L('Login unlocked.', 'الدخول اتفتح.'))}>{L('Unlock login', 'افتح الدخول')}</button>
                    : <button type="button" className="btn sm danger" onClick={() => act(`/api/admin/users/${c.id}/lock`, L('Login locked.', 'الدخول اتقفل.'))}><Icon name="lock" size={14} />{L('Lock login', 'اقفل الدخول')}</button>}
                  <button type="button" className="btn sm" onClick={() => act(`/api/admin/users/${c.id}/reset-limits`, L('Limits reset.', 'الحدود اتصفّرت.'))}>{L('Reset limits', 'صفّر الحدود')}</button>
                  <button type="button" className="btn sm" onClick={() => act(`/api/admin/users/${c.id}/reset-pin`, L('PIN reset.', 'الرقم السري اتمسح.'))}>{L('Reset PIN', 'امسح الرقم السري')}</button>
                  <span className="tiny muted">{c.email}</span>
                </div>
                <div className="row" style={{ gap: 8, flexWrap: 'wrap' }} data-testid="admin-more">
                  <button type="button" className="btn sm" onClick={() => act(`/api/admin/users/${c.id}/logout-all`, L('Signed out everywhere.', 'اتعمله خروج من كل الأجهزة.'))}><Icon name="logout" size={14} />{L('Sign out everywhere', 'خروج من كل الأجهزة')}</button>
                  <button type="button" className="btn sm" onClick={() => act(`/api/admin/users/${c.id}/forget-devices`, L('Remembered devices cleared.', 'الأجهزة المتذكَّرة اتمسحت.'))}>{L('Forget devices', 'انسَ أجهزته')}</button>
                  <button type="button" className="btn sm" onClick={() => act(`/api/admin/users/${c.id}/card`, L('Card frozen.', 'الكارت اتجمّد.'), { action: 'FREEZE' })}><Icon name="snow" size={14} />{L('Freeze card', 'جمّد الكارت')}</button>
                  <button type="button" className="btn sm" onClick={() => act(`/api/admin/users/${c.id}/card`, L('Card active.', 'الكارت اشتغل.'), { action: 'UNFREEZE' })}>{L('Unfreeze card', 'فك تجميد الكارت')}</button>
                  <button type="button" className="btn sm danger" onClick={() => act(`/api/admin/users/${c.id}/card`, L('Card closed.', 'الكارت اتقفل.'), { action: 'CLOSE' })}>{L('Close card', 'اقفل الكارت')}</button>
                  <button type="button" className="btn sm primary" onClick={() => setMsg({ id: c.id, title: '', message: '' })}>{L('Message', 'ابعتله رسالة')}</button>
                </div>
                {msg.id === c.id && (
                  <form className="inset stack" onSubmit={async (e) => { e.preventDefault(); await act('/api/admin/message', L('Sent.', 'اتبعتت.'), { userId: c.id, title: msg.title, message: msg.message }); setMsg({ id: null, title: '', message: '' }); }}>
                    <input className="input" maxLength={60} placeholder={L('Title', 'العنوان')} value={msg.title} onChange={(e) => setMsg({ ...msg, title: e.target.value })} aria-label={L('Title', 'العنوان')} />
                    <textarea className="input" rows={3} maxLength={500} placeholder={L('Message', 'الرسالة')} value={msg.message} onChange={(e) => setMsg({ ...msg, message: e.target.value })} aria-label={L('Message', 'الرسالة')} style={{ height: 'auto', paddingBlock: 10 }} />
                    <div className="row" style={{ gap: 8 }}><button type="submit" className="btn sm primary" disabled={!msg.title || !msg.message}>{L('Send', 'ابعت')}</button><button type="button" className="btn sm" onClick={() => setMsg({ id: null, title: '', message: '' })}>{L('Cancel', 'إلغاء')}</button></div>
                  </form>
                )}
              </div>
            )}
          </section>
        ))}
      </div>
    </>
  );
}
