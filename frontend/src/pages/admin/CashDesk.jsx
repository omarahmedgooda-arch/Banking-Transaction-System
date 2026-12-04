import { useState } from 'react';
import { get, post } from '../../api';
import { ErrorCard, Skeleton, useLoader } from '../../components/ui';
import { useToast } from '../../components/Toast';
import { dateTime, egp } from '../../format';
import { useL } from '../../prefs';

/** Teller: a customer paid cash with a reference — confirm it and the money reaches the account. */
export default function CashDesk() {
  const L = useL();
  const toast = useToast();
  const list = useLoader(() => get('/api/admin/cash'));
  const [ref, setRef] = useState('');
  const [amount, setAmount] = useState('');
  const [busy, setBusy] = useState(false);

  const confirm = async (e) => {
    e?.preventDefault();
    setBusy(true);
    try {
      await post('/api/admin/cash/confirm', { reference: ref.trim(), amount });
      toast(L('Cash received. The money is in the account.', 'الكاش اتستلم والفلوس نزلت في الحساب.'));
      setRef(''); setAmount(''); list.reload();
    } catch (err) { toast(err.message, 'bad'); } finally { setBusy(false); }
  };

  return (
    <main className="stack-lg">
      <h1>{L('Cash desk', 'الخزينة')}</h1>
      <form className="card stack" onSubmit={confirm} data-testid="cash-desk">
        <p className="small muted">{L('The customer gives you the reference and the cash. Count it, then confirm.', 'العميل بيديك الرقم المرجعي والكاش. عدّه، وبعدين أكّد.')}</p>
        <div className="row" style={{ gap: 8, flexWrap: 'wrap' }}>
          <input id="cash-ref" className="input num" dir="ltr" placeholder="D123456789" value={ref} onChange={(e) => setRef(e.target.value.toUpperCase())} style={{ flex: 2, minWidth: 160 }} />
          <input id="cash-amount" className="input num" dir="ltr" inputMode="decimal" placeholder={L('Cash counted', 'المبلغ اللي اتعد')} value={amount} onChange={(e) => setAmount(e.target.value)} style={{ flex: 1, minWidth: 120 }} />
          <button className="btn primary" disabled={busy || !ref || !amount}>{L('Confirm cash', 'أكّد الاستلام')}</button>
        </div>
      </form>
      {list.loading && <Skeleton height={120} />}
      {list.error && <ErrorCard error={list.error} onRetry={list.reload} />}
      {list.data && (
        <div className="card list">
          {list.data.length === 0 && <p className="small muted" style={{ padding: 12 }}>{L('No cash deposits waiting.', 'مفيش إيداعات كاش مستنية.')}</p>}
          {list.data.map((r) => (
            <button key={r.id} type="button" className="tx" style={{ width: '100%', background: 'none', border: 0, textAlign: 'start', cursor: 'pointer' }}
              onClick={() => { setRef(r.reference); setAmount(String(r.amount)); }}>
              <span className="tx-main num" dir="ltr">{r.reference}</span>
              <span className="tiny muted">{dateTime(r.createdAt)}</span>
              <span className="tx-amount num">{egp(r.amount)}</span>
            </button>
          ))}
        </div>
      )}
    </main>
  );
}
