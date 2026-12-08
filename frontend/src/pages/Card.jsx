import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Copy, Eye, EyeOff, RefreshCw, ShoppingBag, Snowflake, Wifi } from 'lucide-react';
import { get, post, put } from '../api';
import PinPad from '../components/PinPad';
import { ErrorCard, Skeleton, TopBar, useLoader } from '../components/ui';
import { useToast } from '../components/Toast';
import { egp } from '../format';
import { dateTime } from '../format';
import { localize } from '../serverText';
import { useL } from '../prefs';

/** "Ershein card": a virtual debit card on the current account. Numbers show only after the PIN or a passkey. */
export default function Card() {
  const L = useL();
  const toast = useToast();
  const card = useLoader(() => get('/api/card'));
  const pays = useLoader(() => get('/api/card/payments'));
  const [full, setFull] = useState(null); // revealed numbers
  const [flipped, setFlipped] = useState(false);
  const [ask, setAsk] = useState(null); // 'reveal' | 'replace'
  const [busy, setBusy] = useState(false);
  const [limit, setLimit] = useState('');

  useEffect(() => { if (card.data) setLimit(card.data.monthlyLimit ?? ''); }, [card.data]);
  // Hide the numbers again after 30 seconds.
  useEffect(() => {
    if (!full) return undefined;
    const id = setTimeout(() => { setFull(null); setFlipped(false); }, 30000);
    return () => clearTimeout(id);
  }, [full]);

  const proof = (p) => (typeof p === 'string' ? { pin: p } : p);
  const onPin = async (p) => {
    setBusy(true);
    try {
      if (ask === 'reveal') {
        setFull(await post('/api/card/reveal', proof(p)));
      } else {
        await post('/api/card/replace', proof(p));
        setFull(null); setFlipped(false);
        toast(L('New card issued. The old one is closed.', 'اتعمل كارت جديد، والقديم اتقفل.'));
        card.reload(); pays.reload();
      }
      setAsk(null);
    } finally { setBusy(false); }
  };

  const freeze = async () => {
    try {
      await post('/api/card/freeze', { frozen: card.data.status !== 'FROZEN' });
      toast(card.data.status === 'FROZEN' ? L('Card unfrozen', 'الكارت اشتغل') : L('Card frozen', 'الكارت اتجمّد'));
      card.reload();
    } catch (e) { toast(e.message, 'bad'); }
  };
  const saveLimits = async (patch) => {
    try {
      await put('/api/card/limits', { monthlyLimit: limit === '' ? null : Number(limit), online: card.data.online, ...patch });
      toast(L('Saved', 'اتحفظ'));
      card.reload();
    } catch (e) { toast(e.message, 'bad'); }
  };
  const copy = (t) => { navigator.clipboard?.writeText(t.replace(/\s/g, '')); toast(L('Copied', 'اتنسخ')); };

  const c = card.data;
  const frozen = c?.status === 'FROZEN';
  return (
    <main className="page narrow">
      <TopBar title={L('Ershein card', 'كارت قرشين')} />
      {card.error ? <ErrorCard error={card.error} retry={card.reload} /> : !c ? <Skeleton h={220} /> : (
        <>
          <div className={`vcard-wrap${flipped ? ' flipped' : ''}`} data-testid="vcard">
            <div className={`vcard front${frozen ? ' frozen' : ''}`} onClick={() => full && setFlipped(true)}>
              <div className="between">
                <img src="/ershein-logo-dark.png" alt="قِرشين Ershein" className="vcard-brand" />
                <Wifi size={22} className="vcard-contactless" />
              </div>
              <span className="vcard-chip" aria-hidden="true" />
              <div className="vcard-number num" dir="ltr" data-testid="vcard-number">{full ? full.number : c.number}</div>
              <div className="between vcard-foot" dir="ltr">
                <span><small>CARD HOLDER</small>{c.holder}</span>
                <span><small>VALID THRU</small><b className="num">{c.expiry}</b></span>
                <span className="vcard-network"><span className="vcard-coins" aria-hidden="true"><i>$</i><i>$</i></span><small>DEBIT · VIRTUAL</small></span>
              </div>
              {frozen && <div className="vcard-frost"><Snowflake size={34} /> {L('Frozen', 'متجمّد')}</div>}
            </div>
            <div className="vcard back" onClick={() => setFlipped(false)}>
              <div className="vcard-stripe" />
              <div className="vcard-sign" dir="ltr"><span>{c.holder}</span><b className="num" data-testid="vcard-cvv">{full?.cvv || '•••'}</b></div>
              <p className="tiny" style={{ opacity: 0.7, margin: '8px 16px' }}>
                {L('Virtual demo card for the Ershein shop only. Not a Visa or Mastercard.', 'كارت تجريبي افتراضي للدفع في متجر قرشين بس، مش Visa ولا Mastercard.')}
              </p>
            </div>
          </div>

          <div className="card-actions">
            <button type="button" className="qa" onClick={() => (full ? (setFull(null), setFlipped(false)) : setAsk('reveal'))} disabled={frozen} data-testid="card-reveal">
              <span className="qa-icon">{full ? <EyeOff size={20} /> : <Eye size={20} />}</span>
              <span className="tiny">{full ? L('Hide', 'إخفاء') : L('Show', 'إظهار')}</span>
            </button>
            <button type="button" className="qa" onClick={freeze} data-testid="card-freeze">
              <span className="qa-icon"><Snowflake size={20} /></span>
              <span className="tiny">{frozen ? L('Unfreeze', 'فك التجميد') : L('Freeze', 'تجميد')}</span>
            </button>
            <button type="button" className="qa" onClick={() => setAsk('replace')} data-testid="card-replace">
              <span className="qa-icon"><RefreshCw size={20} /></span>
              <span className="tiny">{L('New card', 'كارت جديد')}</span>
            </button>
            <Link to="/shop" className="qa" data-testid="card-shop">
              <span className="qa-icon"><ShoppingBag size={20} /></span>
              <span className="tiny">{L('Shop', 'المتجر')}</span>
            </Link>
          </div>

          {full && (
            <section className="card stack" data-testid="card-details">
              {[[L('Card number', 'رقم الكارت'), full.number], [L('Expiry', 'الانتهاء'), full.expiry], ['CVV', full.cvv]].map(([k, v]) => (
                <div key={k} className="between">
                  <span className="small muted">{k}</span>
                  <button type="button" className="btn sm" dir="ltr" onClick={() => copy(v)}><span className="num">{v}</span> <Copy size={14} /></button>
                </div>
              ))}
              <p className="tiny muted">{L('Hidden again in 30 seconds. Tap the card to see the back.', 'هيستخبّوا تاني بعد 30 ثانية. دوس على الكارت تشوف ضهره.')}</p>
            </section>
          )}

          <section className="card stack" data-testid="card-limits">
            <h2 style={{ margin: 0 }}>{L('Controls', 'التحكم')}</h2>
            <div className="between small">
              <span>{L('Spends from', 'بيصرف من')}</span><span className="num" dir="ltr">{L('Current', 'الجاري')} {c.account}</span>
            </div>
            <div className="between">
              <span className="small" style={{ fontWeight: 600 }}>{L('Online payments', 'الدفع أونلاين')}</span>
              <button type="button" role="switch" aria-checked={c.online} aria-label={L('Online payments', 'الدفع أونلاين')} className={`switch${c.online ? ' on' : ''}`}
                onClick={() => saveLimits({ online: !c.online })} data-testid="card-online" />
            </div>
            <div className="field">
              <label htmlFor="card-limit" className="small">{L('Monthly limit (empty = no limit)', 'حد الصرف في الشهر (فاضي = من غير حد)')}</label>
              <div className="row" style={{ gap: 8 }}>
                <input id="card-limit" className="input num" inputMode="decimal" dir="ltr" value={limit} onChange={(e) => setLimit(e.target.value)} placeholder="0" />
                <button type="button" className="btn" onClick={() => saveLimits({})} data-testid="card-limit-save">{L('Save', 'حفظ')}</button>
              </div>
            </div>
            <div className="between small">
              <span className="muted">{L('Spent this month', 'اتصرف الشهر ده')}</span>
              <span className="num">{egp(c.spentThisMonth)}{c.monthlyLimit ? ` / ${egp(c.monthlyLimit)}` : ''}</span>
            </div>
            {c.monthlyLimit > 0 && (
              <div className="bar"><i style={{ width: `${Math.min(100, (c.spentThisMonth / c.monthlyLimit) * 100)}%` }} /></div>
            )}
          </section>

          <h2>{L('Card payments', 'عمليات الكارت')}</h2>
          <section className="card list" data-testid="card-payments">
            {(pays.data || []).length === 0 && <p className="small muted" style={{ padding: 12 }}>{L('No payments yet. Try the Ershein shop.', 'لسه مفيش عمليات. جرّب متجر قرشين.')}</p>}
            {(pays.data || []).map((p) => (
              <div key={p.id} className="tx" style={{ cursor: 'default' }}>
                <div className="tx-main">
                  <p className="small" style={{ fontWeight: 600 }}>{p.merchant}</p>
                  <p className="tiny muted">{dateTime(p.createdAt)} · •••• {p.last4}{p.reason ? ` · ${localize(p.reason)}` : ''}</p>
                </div>
                <span className="stack" style={{ alignItems: 'flex-end', gap: 2 }}>
                  <span className="num small">{egp(p.amount)}</span>
                  <span className={`badge ${p.status === 'PAID' ? 'ok' : p.status === 'DECLINED' ? 'bad' : ''}`}>
                    {p.status === 'PAID' ? L('Paid', 'اتدفع') : p.status === 'DECLINED' ? L('Declined', 'اترفض') : L('Waiting code', 'مستني الكود')}
                  </span>
                </span>
              </div>
            ))}
          </section>
        </>
      )}
      {ask && (
        <PinPad allowPasskey busy={busy} onClose={() => !busy && setAsk(null)}
          title={L('Enter your PIN', 'اكتب الرقم السري')}
          subtitle={ask === 'reveal' ? L('To show the card numbers', 'علشان تشوف أرقام الكارت') : L('To close this card and get a new one', 'علشان تقفل الكارت ده وتاخد واحد جديد')}
          onComplete={onPin} />
      )}
    </main>
  );
}
