import { useParams } from 'react-router-dom';
import { useRef, useState } from 'react';
import { toBlob } from 'html-to-image';
import { ImageDown, Share2 } from 'lucide-react';
import { get } from '../api';
import { ErrorCard, Skeleton, TopBar, useLoader } from '../components/ui';
import { dateTime, egp } from '../format';
import { useL } from '../prefs';
import { localize } from '../serverText';

const TYPE = { TRANSFER: ['Transfer', 'تحويل'], DEPOSIT: ['Deposit', 'إيداع'], WITHDRAWAL: ['Withdrawal', 'سحب'] };

/** A bank-style receipt for one completed transaction. "Download PDF" uses the browser's Save as PDF. */
export default function Receipt() {
  const L = useL();
  const { id } = useParams();
  const { data, error, loading } = useLoader(() => get(`/api/transactions/${id}`));
  const tx = data?.transaction;
  const type = tx ? (TYPE[tx.type] || [tx.type, tx.type]) : null;

  const ref = useRef(null);
  const [busy, setBusy] = useState(false);

  /** The receipt as a picture (PNG) for WhatsApp, Telegram, Messenger, Instagram or the gallery. */
  const image = async () => {
    const blob = await toBlob(ref.current, { pixelRatio: 2, backgroundColor: '#ffffff', cacheBust: true });
    return new File([blob], `ershein-receipt-${tx.reference}.png`, { type: 'image/png' });
  };

  const save = async () => {
    setBusy(true);
    try {
      const file = await image();
      const a = document.createElement('a');
      a.href = URL.createObjectURL(file); a.download = file.name; a.click();
      setTimeout(() => URL.revokeObjectURL(a.href), 2000);
    } finally { setBusy(false); }
  };

  const share = async () => {
    setBusy(true);
    try {
      const file = await image();
      if (navigator.canShare?.({ files: [file] })) {
        await navigator.share({ files: [file], title: L('Ershein receipt', 'إيصال قرشين'), text: `${tx.reference} · ${egp(tx.amount)}` });
      } else {
        await save(); // desktop: download the picture instead
      }
    } catch { /* cancelled */ } finally { setBusy(false); }
  };

  return (
    <main className="page narrow">
      <div className="no-print"><TopBar title={L('Receipt', 'الإيصال')} /></div>
      {loading && <Skeleton height={420} />}
      {error && <ErrorCard error={error} />}
      {tx && (
        <>
          <div className="receipt" ref={ref} data-testid="receipt">
            {tx.status === 'COMPLETED' && <span className="stamp">{L('PAID', 'تم')}</span>}
            <div className="stack" style={{ alignItems: 'center', gap: 4, marginBottom: 10 }}>
              <img src="/ershein-logo.png" alt="Ershein قرشين" style={{ width: 130 }} />
              <p style={{ fontSize: 12, color: '#667085' }}>{L('Transaction receipt', 'إيصال عملية')}</p>
              <p className="num" style={{ fontSize: 30, fontWeight: 800 }}>{egp(tx.amount)}</p>
              <p style={{ fontSize: 13, color: '#1a7f4b', fontWeight: 600 }}>{tx.status === 'COMPLETED' ? L('Completed successfully', 'تمت بنجاح') : tx.status}</p>
            </div>
            <div className="rrow"><span>{L('Type', 'النوع')}</span><span>{L(type[0], type[1])}</span></div>
            {data.fromAccount && <div className="rrow"><span>{L('From', 'من')}</span><span className="num">{data.fromAccount}</span></div>}
            {data.toAccount && <div className="rrow"><span>{L('To', 'إلى')}</span><span className="num">{data.toAccount}</span></div>}
            {tx.counterparty && <div className="rrow"><span>{L('Name', 'الاسم')}</span><span dir="auto">{localize(tx.counterparty)}</span></div>}
            <div className="rrow"><span>{L('Amount', 'المبلغ')}</span><span className="num">{egp(tx.amount)}</span></div>
            <div className="rrow"><span>{L('Fee', 'الرسوم')}</span><span className="num">{egp(tx.fee || 0)}</span></div>
            <div className="rrow"><span>{L('Total', 'الإجمالي')}</span><span className="num" style={{ fontWeight: 700 }}>{egp(Number(tx.amount) + (tx.direction === 'OUT' ? Number(tx.fee || 0) : 0))}</span></div>
            {tx.note && <div className="rrow"><span>{L('Note', 'ملاحظة')}</span><span dir="auto">{tx.note}</span></div>}
            <div className="rrow"><span>{L('Date & time', 'التاريخ والوقت')}</span><span>{dateTime(tx.completedAt || tx.createdAt)}</span></div>
            <div className="rrow" style={{ borderBottom: 0 }}><span>{L('Reference', 'الرقم المرجعي')}</span><span className="num" style={{ fontWeight: 700 }}>{tx.reference}</span></div>
            <p style={{ fontSize: 11, color: '#98a2b3', textAlign: 'center', marginTop: 12 }}>
              {L('Checked by Fraud Guard · Keep this reference if you contact the bank.', 'اتراجعت بـ Fraud Guard · احتفظ بالرقم المرجعي لو كلمت البنك.')}
            </p>
          </div>
          <div className="row no-print" style={{ gap: 8 }}>
            <button type="button" className="btn primary" style={{ flex: 1 }} disabled={busy} onClick={share} data-testid="receipt-share"><Share2 size={18} /> {L('Share', 'شارك')}</button>
            <button type="button" className="btn" style={{ flex: 1 }} disabled={busy} onClick={save} data-testid="receipt-save"><ImageDown size={18} /> {L('Save picture', 'احفظ صورة')}</button>
          </div>
        </>
      )}
    </main>
  );
}
