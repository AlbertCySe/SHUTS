import { Suspense } from 'react';
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom';
import AccountMenu from './AccountMenu';
import LoadingFallback from '../components/LoadingFallback';
import NotificationBell from './NotificationBell';
import Button from '../ui/Button';
import Icon from '../ui/icons';
import styles from './UserLayout.module.css';

const PAGES = [
    { to: '/', label: 'Home', icon: 'home' },
    { to: '/trips', label: 'Trips', icon: 'trips', title: 'Trips' },
    { to: '/bills', label: 'Bills', icon: 'bills', title: 'Bills and wallet' },
    { to: '/vehicles', label: 'Vehicles', icon: 'vehicles', title: 'Vehicles', action: { to: '/vehicles?add', label: 'Add', rest: ' vehicle' } },
];

/** Reached from the account menu */
const ACCOUNT = [{ to: '/profile', title: 'Profile' }];

/** Pages for one task. On phones they have a way back instead of the menu. */
const TASKS = [{ to: '/bills/add-money', title: 'Add money', back: '/bills', backLabel: 'Back to bills' }];

/**
 * Frame of every page for a logged-in user. The menu is at the bottom on phones and at the top on wide screens.
 * Pages with the new look have a `title`. On phones it takes the place of the logo. The main `action` of a page
 * is a link next to its title; very small phones leave out the `rest` of its words.
 */
export default function UserLayout({ onLogout }) {
    const { pathname } = useLocation();
    const { title, back, backLabel, action } = [...PAGES, ...ACCOUNT, ...TASKS].find((page) => page.to === pathname) ?? {};
    return (
        <div className={`shuts ${styles.frame} ${title ? styles.titled : ''} ${back ? styles.task : ''}`}>
            <header className={styles.header}>
                <Link to="/" className={styles.logo}>SHUTS</Link>
                <nav aria-label="Main" className={styles.nav}>
                    {PAGES.map(({ to, label, icon }) => (
                        <NavLink key={to} to={to} end={to === '/'} className={styles.link}><Icon name={icon} />{label}</NavLink>
                    ))}
                </nav>
                <div className={styles.tools}>
                    <NotificationBell />
                    <AccountMenu onLogout={onLogout} />
                </div>
            </header>
            <main>
                {title && (
                    <div className={styles.title}>
                        {back && <Link to={back} aria-label={backLabel} className={styles.back}><Icon name="left" /></Link>}
                        <h1>{title}</h1>
                        {action && (
                            <div className={styles.action}>
                                <Button to={action.to} aria-label={action.label + action.rest}>{action.label}<span>{action.rest}</span></Button>
                            </div>
                        )}
                    </div>
                )}
                <Suspense fallback={<LoadingFallback />}><Outlet /></Suspense>
            </main>
        </div>
    );
}
