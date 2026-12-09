import { useState } from 'react';
import { get, post } from '../../api';
import { useToast } from '../../components/Toast';
import { useLoader } from '../../components/ui';
import { compact, time } from '../../format';
import { useL } from '../../prefs';

/** Open alerts with acknowledge buttons. */
export function AlertsPanel() {
  const L = useL();
  const toast = useToast();
  const { data, reload } = useLoader(() => get('/api/admin/alerts?limit=30'));
  const items = data?.alerts || [];
  const ack = async (id) => {
    try {
      await post(id ? `/api/admin/alerts/${id}/ack` : '/api/admin/alerts/ack-all');
      reload(); window.dispatchEvent(new Event('ershein-alerts'));
    } catch (e) { toast(e.message, 'bad'); }
  };
  return (
    <section className="card stack" id="alerts" data-testid="admin-alerts" style={{ flex: '999 1 520px', minWidth: 0 }}>
      <div className="between">
        <h2>{L('Alerts', 'التنبيهات')} {data?.open > 0 && <span className="badge bad num">{data.open}</span>}</h2>
        {data?.open > 0 && <button type="button" className="btn sm" onClick={() => ack(null)}>{L('Mark all seen', 'علّم الكل اتشاف')}</button>}
      </div>
      {items.length === 0 && <p className="small muted">{L('Nothing needs you right now.', 'مفيش حاجة محتاجاك دلوقتي.')}</p>}
      <div>
        {items.map((a) => (
          <div key={a.id} className="alert-row" style={{ opacity: a.ackAt ? 0.55 : 1 }}>
            <span className={`sev ${a.severity}`} aria-label={a.severity} />
            <div style={{ flex: 1, minWidth: 0 }}>
              <p className="small" style={{ fontWeight: 600 }}>{a.title}</p>
              <p className="tiny muted" style={{ overflowWrap: 'anywhere' }}>{a.message}</p>
              <p className="tiny muted">{time(a.createdAt)}{a.ackBy ? ` · ${L('seen by', 'شافه')} ${a.ackBy}` : ''}</p>
            </div>
            {!a.ackAt && <button type="button" className="btn sm" onClick={() => ack(a.id)}>{L('Seen', 'اتشاف')}</button>}
          </div>
        ))}
      </div>
    </section>
  );
}

/** Bars per day for the last two weeks. */
export function StatsCharts() {
  const L = useL();
  const { data } = useLoader(() => get('/api/admin/stats?days=14'));
  if (!data) return null;
  const chart = (key, label, alt, fmt = (v) => v) => {
    const max = Math.max(1, ...data.map((d) => Number(d[key])));
    return (
      <section className="card stack" style={{ flex: '1 1 300px', minWidth: 0 }} aria-label={label}>
        <div className="between"><h3>{label}</h3><span className="small muted num">{fmt(data.reduce((s, d) => s + Number(d[key]), 0))}</span></div>
        <div className="bars-chart" dir="ltr">
          {data.map((d) => (
            <div key={d.day} className="b" title={`${d.day}: ${fmt(d[key])}`}>
              <i className={alt ? 'alt' : ''} style={{ height: `${(Number(d[key]) / max) * 100}%` }} />
              <span className="num">{d.day.slice(8)}</span>
            </div>
          ))}
        </div>
      </section>
    );
  };
  return (
    <div className="row" style={{ flexWrap: 'wrap', gap: 20, alignItems: 'stretch' }} data-testid="admin-charts">
      {chart('volume', L('Transfer volume (14 days)', 'حجم التحويلات (14 يوم)'), false, compact)}
      {chart('signups', L('New customers', 'عملاء جداد'))}
      {chart('held', L('Stopped by Fraud Guard', 'وقفها Fraud Guard'), true)}
    </div>
  );
}

/** A message to every customer (in-app, push and Telegram). */
export function Broadcast() {
  const L = useL();
  const toast = useToast();
  const [f, setF] = useState({ title: '', message: '' });
  const [busy, setBusy] = useState(false);
  const send = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      const r = await post('/api/admin/message', f);
      toast(L(`Sent to ${r.sent} customers`, `اتبعتت لـ ${r.sent} عميل`));
      setF({ title: '', message: '' });
    } catch (err) { toast(err.message, 'bad'); } finally { setBusy(false); }
  };
  return (
    <form className="card stack" onSubmit={send} style={{ flex: '1 1 280px', minWidth: 0 }} data-testid="admin-broadcast">
      <h2>{L('Message all customers', 'رسالة لكل العملاء')}</h2>
      <input className="input" maxLength={60} placeholder={L('Title', 'العنوان')} value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} aria-label={L('Title', 'العنوان')} />
      <textarea className="input" rows={3} maxLength={500} placeholder={L('e.g. The app will be down for 10 minutes tonight at 2 am.', 'مثلًا: التطبيق هيقف 10 دقايق الساعة 2 بالليل.')} value={f.message}
        onChange={(e) => setF({ ...f, message: e.target.value })} aria-label={L('Message', 'الرسالة')} style={{ height: 'auto', paddingBlock: 10 }} />
      <button type="submit" className="btn primary sm" disabled={busy || !f.title || !f.message}>{L('Send to everyone', 'ابعت للكل')}</button>
    </form>
  );
}
