import { useEffect, useState } from 'react';
import { Delete, Fingerprint, Lock, X } from 'lucide-react';
import { post } from '../api';
import { platformAvailable, usePasskey } from '../passkey';
import { useL } from '../prefs';

/**
 * 6-digit PIN entry (like InstaPay). Calls onComplete(pin) when 6 digits are in;
 * if it throws, the message shows and the dots clear.
 */
/**
 * With allowPasskey, a Face ID / fingerprint button signs instead: onComplete({ passkey }) gets the signature.
 */
export default function PinPad({ title, subtitle, onComplete, onClose, busy, allowPasskey }) {
  const L = useL();
  const [pin, setPin] = useState('');
  const [error, setError] = useState('');
  const [shake, setShake] = useState(false);
  const [bio, setBio] = useState(false);

  useEffect(() => {
    if (!allowPasskey) return;
    (async () => {
      if (!(await platformAvailable())) return;
      try { const o = await post('/api/me/passkeys/confirm-options'); setBio(!!o.available); } catch { /* PIN only */ }
    })();
  }, [allowPasskey]);

  const useBio = async () => {
    setError('');
    try {
      const o = await post('/api/me/passkeys/confirm-options');
      const passkey = await usePasskey(o);
      await onComplete({ passkey });
    } catch (e) {
      setError(e.name === 'NotAllowedError' ? L('Cancelled. Use your PIN or try again.', 'اتلغت. اكتب الرقم السري أو جرّب تاني.') : e.message);
    }
  };

  const press = (d) => { if (pin.length < 6 && !busy) { setError(''); setPin(pin + d); } };
  const back = () => setPin(pin.slice(0, -1));

  useEffect(() => {
    if (pin.length !== 6) return;
    (async () => {
      try {
        await onComplete(pin);
      } catch (e) {
        setError(e.message);
        setShake(true);
        setTimeout(() => setShake(false), 400);
        setPin('');
      }
    })();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pin]);

  useEffect(() => {
    const onKey = (e) => {
      if (/^\d$/.test(e.key)) press(e.key);
      else if (e.key === 'Backspace') back();
      else if (e.key === 'Escape') onClose?.();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  });

  return (
    <div className="overlay" onClick={onClose}>
      <div className="sheet pinpad" role="dialog" aria-modal="true" aria-label={title} onClick={(e) => e.stopPropagation()} data-testid="pinpad">
        <div className="between">
          <span className="row" style={{ gap: 8 }}><Lock size={18} color="var(--copper)" /><h2 style={{ margin: 0 }}>{title}</h2></span>
          {onClose && <button type="button" className="icon-btn" aria-label={L('Close', 'إغلاق')} onClick={onClose}><X size={18} /></button>}
        </div>
        {subtitle && <p className="small muted" style={{ textAlign: 'center' }}>{subtitle}</p>}
        <div className={`pin-dots${shake ? ' shake' : ''}`} aria-label={L(`${pin.length} of 6 digits`, `${pin.length} من 6 أرقام`)}>
          {[0, 1, 2, 3, 4, 5].map((i) => <i key={i} className={i < pin.length ? 'on' : ''} />)}
        </div>
        <p className="error-text" role="alert" style={{ textAlign: 'center', minHeight: 20 }}>{error}</p>
        <div className="pin-keys" dir="ltr">
          {['1', '2', '3', '4', '5', '6', '7', '8', '9'].map((d) => (
            <button key={d} type="button" className="pin-key" data-key={d} onClick={() => press(d)} disabled={busy}>{d}</button>
          ))}
          <span />
          <button type="button" className="pin-key" data-key="0" onClick={() => press('0')} disabled={busy}>0</button>
          <button type="button" className="pin-key" aria-label={L('Delete', 'مسح')} onClick={back} disabled={busy}><Delete size={22} /></button>
        </div>
        {bio && (
          <button type="button" className="btn" onClick={useBio} disabled={busy} data-testid="pin-biometric">
            <Fingerprint size={18} /> {L('Use Face ID / fingerprint', 'أكّد بالبصمة أو الوش')}
          </button>
        )}
        {busy && <p className="small muted" style={{ textAlign: 'center' }}>{L('Checking…', 'بيتأكد…')}</p>}
      </div>
    </div>
  );
}
