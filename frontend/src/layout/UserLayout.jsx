import { Suspense } from 'react';
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom';
import AccountMenu from './AccountMenu';
import LoadingFallback from '../components/LoadingFallback';
import NotificationBell from './NotificationBell';
import Icon from '../ui/icons';
import styles from './UserLayout.module.css';

const PAGES = [
    { to: '/', label: 'Home', icon: 'home' },
    { to: '/trips', label: 'Trips', icon: 'trips', title: 'Trips' },
    { to: '/wallet-bills', label: 'Bills', icon: 'bills' },
    { to: '/vehicles', label: 'Vehicles', icon: 'vehicles' },
];

/**
 * Frame of every page for a logged-in user. The menu is at the bottom on phones and at the top on wide screens.
 * Pages with the new look have a `title`. On phones it takes the place of the logo.
 */
export default function UserLayout({ onLogout }) {
    const { pathname } = useLocation();
    const title = PAGES.find((page) => page.to === pathname)?.title;
    return (
        <div className={`shuts ${styles.frame} ${title ? styles.titled : ''}`}>
            <header className={styles.header}>
                <Link to="/" className={styles.logo}>SHUTS</Link>
                <nav aria-label="Main" className={styles.nav}>
                    {PAGES.map(({ to, label, icon }) => (
                        <NavLink key={to} to={to} end className={styles.link}><Icon name={icon} />{label}</NavLink>
                    ))}
                </nav>
                <div className={styles.tools}>
                    <NotificationBell />
                    <AccountMenu onLogout={onLogout} />
                </div>
            </header>
            <main>
                {title && <h1 className={styles.title}>{title}</h1>}
                <Suspense fallback={<LoadingFallback />}><Outlet /></Suspense>
            </main>
        </div>
    );
}
