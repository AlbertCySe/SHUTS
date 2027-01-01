import { Suspense } from 'react';
import { Link, Outlet } from 'react-router-dom';
import LoadingFallback from '../components/LoadingFallback';
import styles from './GuestLayout.module.css';

/** Frame for people who are not logged in */
export default function GuestLayout() {
    return (
        <div className={`shuts ${styles.frame}`}>
            <header className={styles.header}>
                <Link to="/" className={styles.logo}>SHUTS</Link>
                <span>Smart Highway Usage-Based Tolling System</span>
            </header>
            <main className={styles.main}>
                <Suspense fallback={<LoadingFallback />}><Outlet /></Suspense>
            </main>
            <footer className={styles.footer}>&copy; 2026 Smart Highway Tolling System, MCA final year project</footer>
        </div>
    );
}
