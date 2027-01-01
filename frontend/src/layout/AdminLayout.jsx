import { Suspense } from 'react';
import { Link, NavLink, Outlet } from 'react-router-dom';
import LoadingFallback from '../components/LoadingFallback';
import { getSession } from '../services/auth';
import { useRequests } from '../services/queries';
import useLogOut from './useLogOut';
import styles from './AdminLayout.module.css';

const PAGES = [
    { to: '/admin', label: 'Requests' },
    { to: '/admin/users', label: 'Users' },
    { to: '/admin/vehicles', label: 'Vehicles' },
    { to: '/admin/highways', label: 'Highways' },
    { to: '/admin/billing', label: 'Billing' },
    // Until the new Users and Vehicles pages can do this
    { to: '/admin/wallets', label: 'Top-ups' },
    { to: '/admin/reports', label: 'Reports' },
];

/** Frame of every page for an admin. The menu is at the side on wide screens and at the top on narrow ones. */
export default function AdminLayout({ onLogout }) {
    const { logOut, problem } = useLogOut(onLogout);
    const waiting = useRequests().data?.length;
    return (
        <div className={`shuts ${styles.frame}`}>
            <header className={styles.side}>
                <Link to="/admin" className={styles.logo}>SHUTS</Link>
                <nav aria-label="Main" className={styles.nav}>
                    {PAGES.map(({ to, label }) => (
                        <NavLink key={to} to={to} end={to === '/admin'}>
                            {label}
                            {to === '/admin' && waiting > 0 && (
                                <span className={styles.count}>{waiting}<span className="visually-hidden"> waiting</span></span>
                            )}
                        </NavLink>
                    ))}
                </nav>
                <div className={styles.person}>
                    <span>{getSession()?.name}</span>
                    <button type="button" onClick={logOut}>Log out</button>
                    {problem && <p role="alert">{problem}</p>}
                </div>
            </header>
            <main className={styles.main}>
                <Suspense fallback={<LoadingFallback />}><Outlet /></Suspense>
            </main>
        </div>
    );
}
