import { useState } from 'react';
import { Banknote } from 'lucide-react';
import { post } from '../api';
import { egp, onlyDigits } from '../format';
import { useL } from '../prefs';
import { BackButton } from '../components/ui';

/** A simulated Ershein ATM (public, no login): "Cardless withdrawal" with mobile number + 6-digit code. */
export default function Atm() {
  const L = useL();
  const [phone, setPhone] = useState('');
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [cash, setCash] = useState(null);

  const go = async (e) => {
    e.preventDefault();
    setBusy(true); setError('');
    try { setCash(await post('/api/atm/withdraw', { phone, code })); } catch (err) { setError(err.message); } finally { setBusy(false); }
  };

  return (
    <div className="auth" style={{ background: '#08121C', color: '#EAF2F8', minHeight: '100vh' }} data-testid="atm">
      <BackButton />
      <div className="stack" style={{ alignItems: 'center', gap: 4 }}>
        <img src="/ershein-logo-dark.png" alt="Ershein" style={{ width: 150 }} />
        <p className="small" style={{ opacity: 0.7 }}>ATM · {L('Cardless withdrawal (demo)', 'سحب بدون كارت (تجريبي)')}</p>
      </div>
      {cash ? (
        <div className="stack" style={{ alignItems: 'center', textAlign: 'center', paddingTop: 40 }}>
          <Banknote size={64} color="#7ee2a8" />
          <h1 style={{ color: '#fff' }}>{L('Take your cash', 'خد فلوسك')}</h1>
          <p className="num" style={{ fontSize: 34, fontWeight: 800 }} data-testid="atm-cash">{egp(cash.amount)}</p>
          <p className="small" style={{ opacity: 0.7 }}>{cash.reference}</p>
          <button type="button" className="btn block" onClick={() => { setCash(null); setCode(''); setPhone(''); }}>{L('Done', 'تمام')}</button>
        </div>
      ) : (
        <form className="stack-lg" onSubmit={go} style={{ paddingTop: 30 }}>
          <div className="field"><label htmlFor="atm-phone" style={{ color: '#cfd8ea' }}>{L('Mobile number', 'رقم الموبايل')}</label>
            <input id="atm-phone" className="input num" dir="ltr" inputMode="tel" placeholder="01012345678" value={phone} onChange={(e) => setPhone(e.target.value)} /></div>
          <div className="field"><label htmlFor="atm-code" style={{ color: '#cfd8ea' }}>{L('6-digit code from the app', 'الكود (6 أرقام) من التطبيق')}</label>
            <input id="atm-code" className="input num" dir="ltr" inputMode="numeric" type="password" value={code} onChange={(e) => setCode(onlyDigits(e.target.value, 6))} /></div>
          {error && <div role="alert" className="alert bad small">{error}</div>}
          <button className="btn primary block" disabled={busy}>{busy ? L('Checking…', 'بيتأكد…') : L('Withdraw', 'اسحب')}</button>
        </form>
      )}
    </div>
  );
}
