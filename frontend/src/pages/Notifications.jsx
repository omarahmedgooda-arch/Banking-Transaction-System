import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useToast } from '../components/Toast';
import { egp } from '../format';
import { get, post } from '../api';
import { useAuth } from '../auth';
import Icon from '../components/Icon';
import { ErrorCard, Proverb, Skeleton, TopBar, useLoader } from '../components/ui';
import { dateTime } from '../format';
import { useL } from '../prefs';
import { localize } from '../serverText';

const icons = {
  LOCK: ['lock', 'var(--bad)'],
  HOLD: ['shieldAlert', 'var(--bad)'],
  REVIEW: ['shieldCheck', 'var(--accent)'],
  COACH: ['coin', 'var(--copper)'],
  GOAL: ['goal', 'var(--ok)'],
  INTEREST: ['coin', 'var(--ok)'],
  WELCOME: ['home', 'var(--accent)'],
  RECEIVED: ['coin', 'var(--ok)'],
};

const isArabic = (s) => /[؀-ۿ]/.test(s) && !/[a-zA-Z]/.test(s);

/** Transfers waiting for the customer's answer. Lives here (not on the transfer screen) on purpose. */
function PendingActions() {
  const L = useL();
  const toast = useToast();
  const pending = useLoader(() => get('/api/transactions/pending'));
  const [busy, setBusy] = useState(0);
  const [answered, setAnswered] = useState({});
  const items = (pending.data || []).filter((t) => !answered[t.id]);
  if (!items.length) return null;

  const answer = async (t, mine) => {
    setBusy(t.id);
    try {
      if (mine) {
        await post(`/api/transactions/${t.id}/confirm`);
        toast(L('Thanks. The officer will see that it was you.', 'تمام. الموظف هيعرف إنه إنت.'));
      } else {
        await post(`/api/transactions/${t.id}/cancel`, { freezeAccount: true });
        toast(L('Cancelled. We froze the account to keep it safe.', 'اتلغى. وجمّدنا الحساب علشان أمانك.'), 'bad');
      }
      setAnswered((a) => ({ ...a, [t.id]: true }));
    } catch (err) {
      toast(err.message, 'bad');
    } finally {
      setBusy(0);
    }
  };

  return (
    <div className="stack" data-testid="pending-actions">
      {items.map((t) => (
        <div key={t.id} className="card stack" style={{ borderColor: 'var(--bad)' }}>
          <div className="row" style={{ gap: 10 }}>
            <Icon name="shieldAlert" size={20} color="var(--bad)" />
            <h3 style={{ margin: 0 }}>{L('Was this you?', 'ده إنت؟')}</h3>
          </div>
          <p className="small">{t.status === 'PENDING_OTP'
            ? L(`A transfer of ${egp(t.amount)} is waiting for its code.`, `فيه تحويل ${egp(t.amount)} مستني الكود.`)
            : L(`A transfer of ${egp(t.amount)} (${t.reference}) is on hold for review.`, `فيه تحويل ${egp(t.amount)} (${t.reference}) متوقف للمراجعة.`)}</p>
          <div className="row" style={{ gap: 8 }}>
            {t.status === 'PENDING_REVIEW' && (
              <button type="button" className="btn primary" style={{ flex: 1 }} disabled={busy === t.id} onClick={() => answer(t, true)}>{L('Yes, it was me', 'أيوه أنا')}</button>
            )}
            <button type="button" className="btn danger" style={{ flex: 1 }} disabled={busy === t.id} onClick={() => answer(t, false)}>{L('Not me — cancel & lock', 'مش أنا، الغي واقفل')}</button>
          </div>
        </div>
      ))}
    </div>
  );
}

/** "5od balak": everything that happened to your money and account. */
export default function Notifications() {
  const L = useL();
  const { setUnread } = useAuth();
  const { data, error, loading, reload } = useLoader(() => get('/api/notifications'));

  useEffect(() => {
    post('/api/notifications/read-all').then(() => setUnread(0)).catch(() => {});
  }, [setUnread]);

  return (
    <main className="page narrow">
      <TopBar title={L('Notifications', 'الإشعارات')} />
      <PendingActions />
      <Link to="/messages" className="card tight between" style={{ textDecoration: 'none', color: 'inherit' }}>
        <span className="row" style={{ gap: 8 }}><Icon name="key" size={16} color="var(--copper)" /> {L('Phone messages (codes)', 'رسايل الموبايل (الأكواد)')}</span>
        <span className="muted">›</span>
      </Link>
      {loading && <Skeleton height={240} />}
      {error && <ErrorCard error={error} onRetry={reload} />}
      {data?.length === 0 && <p className="small muted" style={{ textAlign: 'center', padding: 32 }}>{L("You're all caught up.", 'مفيش جديد.')}</p>}
      {data?.length > 0 && (
        <div className="card list">
          {data.map((n) => {
            const [icon, color] = icons[n.kind] || ['bell', 'var(--muted)'];
            // Newer notifications carry their own Arabic; older ones are translated from the English.
            const arabic = document.documentElement.lang === 'ar';
            const title = arabic && n.titleAr ? n.titleAr : n.title;
            const message = arabic && n.messageAr ? n.messageAr : localize(n.message);
            return (
              <div key={n.id} className="tx" style={{ alignItems: 'flex-start' }}>
                <div className="tx-icon"><Icon name={icon} size={18} color={color} /></div>
                <div className="tx-main stack" style={{ gap: 2 }}>
                  <div className="between">
                    {isArabic(title)
                      ? <p dir="rtl" style={{ fontWeight: 700, fontSize: 14 }}>{title}</p>
                      : <p dir="auto" style={{ fontWeight: 600, fontSize: 14 }}>{localize(title)}</p>}
                    {!n.read && <span className="badge accent">{L('New', 'جديد')}</span>}
                  </div>
                  <p className="small" dir="auto" style={{ color: 'var(--text)' }}>{message}</p>
                  <p className="tiny muted">{dateTime(n.createdAt)}</p>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </main>
  );
}
