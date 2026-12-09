import { useEffect, useLayoutEffect, useState } from 'react';
import { usePrefs } from '../prefs';

/** The guided tour shown the first time a customer opens the home screen (and from the "?" button). */
const STEPS = [
  { sel: null, ar: ['أهلاً بيك في قرشين 👋', 'قرشين بيساعدك تعرف فلوسك بتروح فين، وتعمل خطة تحوّش بيها لهدفك، وكمان تحوّل فلوس بأمان. هوريك الأماكن المهمة في 30 ثانية.'],
    en: ['Welcome to Ershein 👋', 'Ershein shows where your money goes, builds a plan to reach your goal, and moves money safely. A 30-second look around.'] },
  { sel: '[data-tour="budget"]', ar: ['ميزانية الشهر', 'هنا فاضلك قد إيه من ميزانيتك والأيام الباقية. اللون بيقلب أصفر ثم أحمر لما تقرب تخلص.'],
    en: ['This month’s budget', 'How much is left and how many days remain. It turns amber, then red, as you get close.'] },
  { sel: '.fab', ar: ['سجّل مصروف في ثانية', 'الزرار ده أهم زرار: اكتب المبلغ واختار البند. أو صوّر الفاتورة.'],
    en: ['Log a spend in a second', 'The most important button: type the amount and pick a category, or snap the receipt.'] },
  { sel: '[data-tour="actions"]', ar: ['أهم حاجاتك هنا', 'تحويل (بالرقم السري)، حساباتك، خطتك الشهرية اللي بتتنزل PDF، والتزاماتك: الجمعيات والديون وتقسيم الفواتير.'],
    en: ['The essentials in one row', 'Transfer (with your PIN), your accounts, your monthly plan (PDF), and your commitments: gam\'eyas, debts and bill splits.'] },
  { sel: '[data-tour="starter"]', ar: ['ابدأ من هنا', 'خطوات بسيطة تخلّص بيها إعداد حسابك. كل ما تعمل خطوة بتتشطب.'],
    en: ['Start here', 'Small steps to finish setting up. Each one ticks off when done.'] },
  { sel: 'nav.tabbar a[href="/chat"]', ar: ['اسأل قرشين', 'اسأله أي حاجة: «صرفت كام على الأكل؟» أو «اعملي خطة أحوّش 5000».'],
    en: ['Ask Ershein', 'Ask anything: "How much on food?" or "Plan to save 5,000".'] },
];

export default function Tour({ onDone }) {
  const { ar } = usePrefs();
  const [i, setI] = useState(0);
  const [box, setBox] = useState(null);
  const steps = STEPS.filter((s) => !s.sel || document.querySelector(s.sel));
  const step = steps[Math.min(i, steps.length - 1)];

  useLayoutEffect(() => {
    if (!step.sel) { setBox(null); return; }
    const el = document.querySelector(step.sel);
    if (!el) { setBox(null); return; }
    el.scrollIntoView({ block: 'center', behavior: 'instant' });
    const r = el.getBoundingClientRect();
    setBox({ top: r.top - 6, left: r.left - 6, width: r.width + 12, height: r.height + 12 });
  }, [i, step.sel]);

  useEffect(() => {
    const onKey = (e) => { if (e.key === 'Escape') onDone(); };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onDone]);

  const [title, body] = ar ? step.ar : step.en;
  const last = i >= steps.length - 1;
  const vh = window.innerHeight;
  const tipTop = box ? (box.top + box.height + 190 < vh ? box.top + box.height + 10 : Math.max(10, box.top - 180)) : vh / 2 - 110;

  return (
    <div className="tour-mask" role="dialog" aria-modal="true" aria-label={title} data-testid="tour">
      {box ? <div className="tour-hole" style={box} /> : <div className="tour-hole" style={{ top: vh / 2, left: '50%', width: 0, height: 0 }} />}
      <div className="tour-tip" style={{ top: tipTop, left: '50%', transform: 'translateX(-50%)' }}>
        <div className="tour-steps">{steps.map((s, k) => <i key={k} className={k === i ? 'on' : ''} />)}</div>
        <h3>{title}</h3>
        <p className="small">{body}</p>
        <div className="between">
          <button type="button" className="link-btn small" onClick={onDone}>{ar ? 'تخطّي' : 'Skip'}</button>
          <div className="row" style={{ gap: 6 }}>
            {i > 0 && <button type="button" className="btn sm" onClick={() => setI(i - 1)}>{ar ? 'رجوع' : 'Back'}</button>}
            <button type="button" className="btn sm primary" onClick={() => (last ? onDone() : setI(i + 1))} data-testid="tour-next">
              {last ? (ar ? 'يلا نبدأ' : 'Let’s go') : (ar ? 'التالي' : 'Next')}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
