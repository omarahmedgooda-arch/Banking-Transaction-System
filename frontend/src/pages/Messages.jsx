import { useEffect } from 'react';
import { get } from '../api';
import { ErrorCard, Skeleton, TopBar, useLoader } from '../components/ui';
import { dateTime } from '../format';
import { useL } from '../prefs';

/**
 * The simulated phone SMS app: where transfer codes arrive (plus a push notification, and e-mail when it's on).
 * It is a separate page on purpose, so the code is never shown on the transfer screen itself.
 */
export default function Messages() {
  const L = useL();
  const sms = useLoader(() => get('/api/sms'));
  useEffect(() => {
    const t = setInterval(() => sms.reload(), 5000);
    return () => clearInterval(t);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  return (
    <main className="page narrow">
      <TopBar title={L('Phone messages', 'رسايل الموبايل')} />
      <p className="small muted">{L('Simulated SMS from Ershein. On a real phone these arrive as text messages; codes also come as a notification.',
        'رسايل SMS تجريبية من قرشين. على الموبايل الحقيقي بتوصل كرسالة عادية، والكود كمان بيوصل كإشعار.')}</p>
      {sms.loading && <Skeleton height={160} />}
      {sms.error && <ErrorCard error={sms.error} onRetry={sms.reload} />}
      {sms.data?.length === 0 && <p className="small muted" style={{ textAlign: 'center', padding: 24 }}>{L('No messages yet.', 'مفيش رسايل لسه.')}</p>}
      <div className="stack" data-testid="sms-list">
        {sms.data?.map((m) => (
          <div key={m.id} className="sms">
            <img className="app-icon" src="/ershein-coin.png" alt="" />
            <div className="stack" style={{ gap: 2 }}>
              <div className="between"><span className="tiny" style={{ fontWeight: 600 }}>ERSHEIN · SMS</span><span className="tiny muted">{dateTime(m.createdAt)}</span></div>
              <p className="small sms-text">{m.message}</p>
            </div>
          </div>
        ))}
      </div>
    </main>
  );
}
