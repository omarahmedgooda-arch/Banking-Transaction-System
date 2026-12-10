import { useEffect, useState } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { Send } from 'lucide-react';
import { get, post } from '../api';
import { useAuth } from '../auth';
import { useToast } from '../components/Toast';
import { openTelegram } from '../telegram';
import { useL } from '../prefs';

/**
 * A new customer's first stop: confirm on Telegram that the mobile number is theirs (REG-1, NTF-3).
 * Doing it links the bot at the same time, so codes and alerts reach Telegram from day one.
 * The page checks by itself every few seconds and moves on as soon as Telegram confirms.
 */
export default function ConfirmPhone() {
  const L = useL();
  const toast = useToast();
  const { user, ready, refresh, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const next = location.state?.from || '/profile?open=1';
  const [opened, setOpened] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!user?.phoneCheck) return undefined;
    let stop = false;
    const check = async () => {
      if (stop) return;
      try {
        const s = await get('/api/me/telegram');
        if (!s.phoneCheck && !stop) {
          stop = true;
          toast(L('Your mobile number is confirmed and Telegram is linked.', 'رقم موبايلك اتأكد وتليجرام اتربط.'));
          await refresh();
          navigate(next, { replace: true });
        }
      } catch { /* the next check will try again */ }
    };
    const id = setInterval(check, 3000);
    const onShow = () => { if (!document.hidden) check(); }; // back from Telegram: check at once
    document.addEventListener('visibilitychange', onShow);
    window.addEventListener('focus', onShow);
    return () => { stop = true; clearInterval(id); document.removeEventListener('visibilitychange', onShow); window.removeEventListener('focus', onShow); };
  }, [user?.phoneCheck]); // eslint-disable-line react-hooks/exhaustive-deps

  if (!ready) return null;
  if (!user) return <Navigate to="/login" replace />;
  if (!user.phoneCheck) return <Navigate to={user.role === 'ADMIN' ? '/admin' : next} replace />;

  const open = async () => {
    setBusy(true); setError('');
    try { await openTelegram(); setOpened(true); } catch (e) { setError(e.message); } finally { setBusy(false); }
  };
  // No Telegram: go on now; the number stays unconfirmed and can be confirmed later from Security.
  const skip = async () => {
    setBusy(true); setError('');
    try {
      await post('/api/me/phone-check/skip', {});
      await refresh();
      navigate(next, { replace: true });
    } catch (e) { setError(e.message); } finally { setBusy(false); }
  };
  const phone = user.phone ? `${user.phone.slice(0, 3)}•••••${user.phone.slice(-3)}` : '';

  return (
    <div className="auth" data-testid="confirm-phone">
      <div className="stack" style={{ alignItems: 'center', textAlign: 'center', paddingTop: 24 }}>
        <div className="tx-icon" style={{ width: 64, height: 64, borderRadius: '50%', background: 'var(--line)' }}><Send size={30} color="var(--copper)" /></div>
        <h1 style={{ fontSize: 22 }}>{L('Confirm your mobile number', 'أكّد رقم موبايلك')}</h1>
        {phone && <p className="num" dir="ltr" style={{ fontWeight: 600 }}>{phone}</p>}
        <p className="small muted">{L('One step on Telegram: it confirms the number is yours and links our bot, so your codes and alerts reach you there.',
          'خطوة واحدة على تليجرام: بتأكد إن الرقم بتاعك وبتربط البوت، علشان الأكواد والتنبيهات توصلك هناك.')}</p>
      </div>
      <ol className="small stack" style={{ gap: 6, paddingInlineStart: 20 }}>
        <li>{L('Tap “Open Telegram”.', 'دوس «افتح تليجرام».')}</li>
        <li>{L('Press Start in the bot.', 'دوس Start في البوت.')}</li>
        <li>{L('Press “Share my number”, then come back here.', 'دوس «شارك رقمي» وارجع هنا.')}</li>
      </ol>
      {error && <p className="error-text" role="alert">{error}</p>}
      <button type="button" className="btn primary block" disabled={busy} onClick={open} data-testid="open-telegram">
        {opened ? L('Open Telegram again', 'افتح تليجرام تاني') : L('Open Telegram', 'افتح تليجرام')}
      </button>
      {opened && <p className="tiny muted" style={{ textAlign: 'center' }}>{L('Waiting for Telegram… this page moves on by itself.', 'مستنيين تليجرام… الصفحة هتكمّل لوحدها.')}</p>}
      <button type="button" className="btn block" disabled={busy} onClick={skip} data-testid="skip-telegram">
        {L("I don't have Telegram now", 'معنديش تليجرام دلوقتي')}
      </button>
      <p className="tiny muted" style={{ textAlign: 'center' }}>{L('You can use Ershein without it. Your number stays unconfirmed, so it can\'t be used at the ATM until you confirm it from Security.',
        'تقدر تستخدم قرشين من غيره. رقمك هيفضل مش مؤكد، فمش هينفع تسحب بيه من الـ ATM لحد ما تأكده من «الأمان».')}</p>
      <div className="spacer" />
      <p className="tiny muted" style={{ textAlign: 'center' }}>{L('Telegram must use this same number. Wrong number? Log out and contact Ershein.', 'لازم تليجرام يكون على نفس الرقم ده. الرقم غلط؟ اخرج وكلّم قرشين.')}</p>
      <button type="button" className="btn block" onClick={logout}>{L('Log out', 'خروج')}</button>
    </div>
  );
}
