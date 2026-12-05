import { useEffect, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { Fingerprint } from 'lucide-react';
import { post } from '../api';
import { useAuth } from '../auth';
import { isNative } from '../native';
import { addDevicePasskey, bioAskLater, bioAskedRecently, bioUser, platformAvailable } from '../passkey';
import { useToast } from './Toast';
import { useL } from '../prefs';

const SKIP = ['/login', '/register', '/welcome', '/change-password', '/complete-profile', '/confirm-phone', '/atm'];

/**
 * After a login with the password, asks once whether this device should log in with Face ID / fingerprint next time,
 * so nobody has to find the option on the Security page by chance.
 */
export default function BioPrompt() {
  const L = useL();
  const toast = useToast();
  const { user, ready } = useAuth();
  const { pathname } = useLocation();
  const [show, setShow] = useState(false);
  const [busy, setBusy] = useState(false);

  const blocked = !ready || !user || user.mustChangePassword || user.completeProfile || user.phoneCheck || SKIP.includes(pathname);

  useEffect(() => {
    if (blocked || isNative() || bioUser() === user.username.toLowerCase() || bioAskedRecently(user.username)) {
      setShow(false);
      return undefined;
    }
    let live = true;
    const t = setTimeout(() => platformAvailable().then((ok) => { if (live && ok) setShow(true); }), 1200);
    return () => { live = false; clearTimeout(t); };
  }, [blocked, user?.username]); // eslint-disable-line react-hooks/exhaustive-deps

  if (!show || blocked) return null;

  const later = () => { bioAskLater(user.username); setShow(false); };
  const add = async () => {
    setBusy(true);
    try {
      await addDevicePasskey(post, user.username);
      toast(L('Done. Next time just use your fingerprint / face.', 'تمام. المرة الجاية ادخل ببصمتك / وشك على طول.'));
      setShow(false);
    } catch (e) {
      if (e?.name === 'NotAllowedError') later();
      else toast(e.message, 'bad');
    } finally { setBusy(false); }
  };

  return (
    <div className="overlay" onClick={later}>
      <div className="sheet stack" role="dialog" aria-modal="true" aria-label={L('Fingerprint login', 'الدخول بالبصمة')} onClick={(e) => e.stopPropagation()} data-testid="bio-prompt" style={{ alignItems: 'center', textAlign: 'center' }}>
        <div className="tx-icon" style={{ width: 64, height: 64, borderRadius: '50%', background: 'var(--line)' }}><Fingerprint size={34} color="var(--copper)" /></div>
        <h2 style={{ margin: 0 }}>{L('Log in with your fingerprint?', 'تدخل ببصمتك المرة الجاية؟')}</h2>
        <p className="small muted">{L('Use this device’s fingerprint, Face ID or Windows Hello instead of typing your username and password every time.',
          'استخدم بصمة الجهاز ده أو Face ID أو Windows Hello بدل ما تكتب اسم المستخدم والباسورد كل مرة.')}</p>
        <button type="button" className="btn primary block" disabled={busy} onClick={add} data-testid="bio-add">{L('Turn on fingerprint login', 'فعّل الدخول بالبصمة')}</button>
        <button type="button" className="btn block" disabled={busy} onClick={later}>{L('Later', 'بعدين')}</button>
      </div>
    </div>
  );
}
