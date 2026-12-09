import { useEffect, useRef, useState } from 'react';
import { Link, NavLink, Outlet } from 'react-router-dom';
import { Bell } from 'lucide-react';
import { get } from '../../api';
import { useToast } from '../../components/Toast';
import { useAuth } from '../../auth';
import Icon from '../../components/Icon';
import { useL, usePrefs } from '../../prefs';

export default function AdminLayout() {
  const { user, logout } = useAuth();
  const { prefs, update } = usePrefs();
  const L = useL();
  const toast = useToast();
  const [open, setOpen] = useState(0);
  const last = useRef(null);
  // New alerts: the bell counts them, plays a short tone and shows a toast.
  useEffect(() => {
    let stop = false;
    const poll = async () => {
      try {
        const r = await get('/api/admin/alerts?open=1&limit=1');
        if (stop) return;
        if (last.current !== null && r.open > last.current) {
          toast(r.alerts[0] ? `${r.alerts[0].title}: ${r.alerts[0].message}` : L('New alert', 'تنبيه جديد'), 'bad');
          try {
            const ctx = new (window.AudioContext || window.webkitAudioContext)();
            const o = ctx.createOscillator(); const g = ctx.createGain();
            o.frequency.value = 880; g.gain.value = 0.06; o.connect(g); g.connect(ctx.destination); o.start(); o.stop(ctx.currentTime + 0.18);
          } catch { /* no sound */ }
        }
        last.current = r.open;
        setOpen(r.open);
      } catch { /* offline */ }
    };
    poll();
    const id = setInterval(poll, 20000);
    window.addEventListener('ershein-alerts', poll);
    return () => { stop = true; clearInterval(id); window.removeEventListener('ershein-alerts', poll); };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  const links = [
    { to: '/admin', icon: 'grid', label: L('Overview', 'نظرة عامة'), end: true },
    { to: '/admin/reviews', icon: 'shield', label: L('Review queue', 'قايمة المراجعة') },
    { to: '/admin/cash', icon: 'cash', label: L('Cash desk', 'الخزينة') },
    { to: '/admin/customers', icon: 'users', label: L('Customers', 'العملاء') },
    { to: '/admin/audit', icon: 'doc', label: L('Audit log', 'سجل المراجعة') },
    { to: '/admin/rules', icon: 'sliders', label: L('Fraud rules', 'قواعد الاحتيال') },
  ];
  return (
    <div className="admin">
      <nav className="admin-nav" aria-label="Admin">
        <div className="row brand-row" style={{ padding: '0 8px 20px', gap: 10 }}>
          <img src="/ershein-coin.png" alt="" width="36" height="36" style={{ borderRadius: "50%" }} />
          <div>
            <p style={{ fontWeight: 700 }}>{L('Ershein', 'قِرشين')}</p>
            <p className="tiny muted">{L('Admin console', 'لوحة الموظفين')}</p>
          </div>
          <Link to="/admin#alerts" className="icon-btn" style={{ marginInlineStart: 'auto', position: 'relative' }} aria-label={L(`${open} open alerts`, `${open} تنبيه مفتوح`)} data-testid="admin-bell">
            <Bell size={18} />{open > 0 && <span className="alert-count num">{open > 99 ? '99+' : open}</span>}
          </Link>
        </div>
        {links.map((l) => (
          <NavLink key={l.to} to={l.to} end={l.end}>
            <Icon name={l.icon} size={18} />{l.label}
          </NavLink>
        ))}
        <div className="spacer" />
        <div className="brand-row stack" style={{ gap: 8, padding: '12px 8px 0' }}>
          <div className="seg" style={{ width: '100%' }}>
            <button type="button" className={prefs.lang === 'ar' ? 'on' : ''} onClick={() => update({ lang: 'ar' })}>عربي</button>
            <button type="button" className={prefs.lang === 'en' ? 'on' : ''} onClick={() => update({ lang: 'en' })}>EN</button>
          </div>
          <p className="tiny muted">{L('Signed in as', 'داخل باسم')} <span dir="ltr">{user?.username}</span></p>
          <button type="button" className="btn sm" onClick={logout}><Icon name="logout" size={16} />{L('Log out', 'خروج')}</button>
        </div>
      </nav>
      <main className="admin-main">
        <Outlet />
      </main>
    </div>
  );
}
