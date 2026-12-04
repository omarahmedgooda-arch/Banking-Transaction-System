import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { Eye, EyeOff } from 'lucide-react';
import { post } from '../api';
import { useL } from '../prefs';
import PinPad from './PinPad';
import SetPin from './SetPin';

/**
 * Balances stay hidden (•••••) until the customer confirms with the PIN or Face ID / fingerprint,
 * then show for 30 seconds, like a mobile wallet. One reveal shows every balance on screen.
 */
const SHOW_MS = 30000;
const Ctx = createContext({ shown: false, reveal: () => {}, hide: () => {} });

export function BalanceProvider({ children }) {
  const L = useL();
  const [until, setUntil] = useState(0);
  const [ask, setAsk] = useState(false);
  const [needPin, setNeedPin] = useState(false);
  const [busy, setBusy] = useState(false);
  const [, tick] = useState(0);
  const timer = useRef(null);

  useEffect(() => {
    clearTimeout(timer.current);
    if (until > Date.now()) timer.current = setTimeout(() => tick((n) => n + 1), until - Date.now() + 50);
    return () => clearTimeout(timer.current);
  }, [until]);

  const shown = until > Date.now();
  const reveal = useCallback(() => setAsk(true), []);
  const hide = useCallback(() => setUntil(0), []);

  const check = async (p) => {
    setBusy(true);
    try {
      await post('/api/me/verify', typeof p === 'string' ? { pin: p } : p);
      setUntil(Date.now() + SHOW_MS);
      setAsk(false);
    } catch (e) {
      if (e.code === 'PIN_NOT_SET') { setAsk(false); setNeedPin(true); return; }
      throw e;
    } finally { setBusy(false); }
  };

  return (
    <Ctx.Provider value={{ shown, reveal, hide }}>
      {children}
      {ask && <PinPad allowPasskey busy={busy} title={L('Show balance', 'إظهار الرصيد')}
        subtitle={L('It hides again after 30 seconds.', 'هيستخبى تاني بعد 30 ثانية.')}
        onComplete={check} onClose={() => !busy && setAsk(false)} />}
      {needPin && <SetPin onClose={() => setNeedPin(false)} onDone={() => { setNeedPin(false); setAsk(true); }} />}
    </Ctx.Provider>
  );
}

export const useBalance = () => useContext(Ctx);

/** A money amount that is masked until revealed. `format` turns the number into text. */
export function Hidden({ value, format, className, style, mask = '•••••' }) {
  const { shown, reveal } = useBalance();
  const L = useL();
  if (shown) return <span className={className} style={style}>{format(value)}</span>;
  return (
    <button type="button" className={`masked ${className || ''}`} style={style} onClick={(e) => { e.preventDefault(); e.stopPropagation(); reveal(); }}
      aria-label={L('Show balance', 'إظهار الرصيد')} data-testid="balance-masked">{mask}</button>
  );
}

/** The eye button next to a balance. */
export function EyeToggle({ size = 18, className = 'icon-btn', style }) {
  const { shown, reveal, hide } = useBalance();
  const L = useL();
  return (
    <button type="button" className={className} style={style} onClick={shown ? hide : reveal}
      aria-label={shown ? L('Hide balance', 'إخفاء الرصيد') : L('Show balance', 'إظهار الرصيد')} data-testid="balance-eye">
      {shown ? <EyeOff size={size} /> : <Eye size={size} />}
    </button>
  );
}
