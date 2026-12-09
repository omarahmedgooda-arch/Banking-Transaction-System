import { useState } from 'react';
import { KeyRound, X } from 'lucide-react';
import { post } from '../api';
import { useL } from '../prefs';
import { onlyDigits } from '../format';
import { useToast } from './Toast';

/** Create or change the 6-digit transfer PIN. Needs the login password. */
export default function SetPin({ onClose, onDone, change = false, page = false }) {
  const L = useL();
  const toast = useToast();
  const [f, setF] = useState({ password: '', pin: '', pin2: '' });
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const digits = (v) => onlyDigits(v, 6);

  const save = async (e) => {
    e.preventDefault();
    if (!f.password) return setError(L('Enter your password.', 'اكتب الباسورد.'));
    if (!/^\d{6}$/.test(f.pin)) return setError(L('The PIN must be 6 digits.', 'الرقم السري لازم يكون 6 أرقام.'));
    if (f.pin !== f.pin2) return setError(L("The two PINs don't match.", 'الرقمين مش زي بعض.'));
    setBusy(true);
    setError('');
    try {
      await post('/api/me/pin', { password: f.password, pin: f.pin });
      toast(L('PIN saved', 'الرقم السري اتحفظ'));
      onDone?.();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const form = (
      <form className={page ? 'stack' : 'sheet'} role={page ? undefined : 'dialog'} aria-modal={page ? undefined : 'true'}
        onClick={(e) => e.stopPropagation()} onSubmit={save} noValidate data-testid="set-pin">
        <div className="between">
          <span className="row" style={{ gap: 8 }}><KeyRound size={18} color="var(--copper)" />
            <h2 style={{ margin: 0 }}>{change ? L('Change transfer PIN', 'غيّر الرقم السري للتحويل') : L('Create your transfer PIN', 'اعمل الرقم السري للتحويل')}</h2></span>
          {!page && <button type="button" className="icon-btn" aria-label={L('Close', 'إغلاق')} onClick={onClose}><X size={18} /></button>}
        </div>
        <p className="small muted">{L('6 digits, asked before every transfer — like InstaPay. Don\'t use 123456 or your birthday, and never share it.',
          '6 أرقام، هيتطلب منك قبل أي تحويل زي InstaPay. ماتستخدمش 123456 ولا تاريخ ميلادك، وماتقولوش لحد.')}</p>
        {error && <div role="alert" className="alert bad small">{error}</div>}
        <div className="field">
          <label htmlFor="pin-pass">{L('Your login password', 'باسورد الدخول')}</label>
          <input id="pin-pass" type="password" className="input" autoComplete="current-password" value={f.password}
            onChange={(e) => setF({ ...f, password: e.target.value })} />
        </div>
        <div className="field">
          <label htmlFor="pin-new">{L('New PIN (6 digits)', 'الرقم السري (6 أرقام)')}</label>
          <input id="pin-new" type="password" className="input num" inputMode="numeric" autoComplete="off" maxLength={6} dir="ltr"
            value={f.pin} onChange={(e) => setF({ ...f, pin: digits(e.target.value) })} />
        </div>
        <div className="field">
          <label htmlFor="pin-new2">{L('Type it again', 'اكتبه تاني')}</label>
          <input id="pin-new2" type="password" className="input num" inputMode="numeric" autoComplete="off" maxLength={6} dir="ltr"
            value={f.pin2} onChange={(e) => setF({ ...f, pin2: digits(e.target.value) })} />
        </div>
        <button className="btn primary block" disabled={busy}>{busy ? L('Saving…', 'بيحفظ…') : L('Save PIN', 'احفظ الرقم السري')}</button>
      </form>
  );
  return page ? form : <div className="overlay" onClick={onClose}>{form}</div>;
}
