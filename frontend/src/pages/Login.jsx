import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { getRequest } from '../services/api';
import { login, logout } from '../services/auth';
import Button from '../ui/Button';
import Field from '../ui/Field';
import RoadBand from '../ui/RoadBand';
import styles from './Guest.module.css';

const EXAMPLE = {
    highwayName: 'Chennai-Bangalore Highway', vehicleType: 'CAR',
    fromKm: 12, toKm: 151, roadKm: 327, ratePerKm: 2.5, amount: 347.5,
};

/** The first page for guests: log in as a user or an admin, and what SHUTS does */
export default function Login({ setUserRole }) {
    const forAdmin = useParams().as === 'admin';
    return (
        <div className={styles.start}>
            <section className={styles.sign}><h1>Pay only for the kilometres you drive</h1></section>
            <section aria-labelledby="login" className={styles.card}>
                <nav aria-label="Who is logging in" className={styles.roles}>
                    <Link to="/login" replace aria-current={forAdmin ? undefined : 'true'}>User</Link>
                    <Link to="/login/admin" replace aria-current={forAdmin ? 'true' : undefined}>Admin</Link>
                </nav>
                <LoginForm key={forAdmin} forAdmin={forAdmin} setUserRole={setUserRole} />
            </section>
            <RoadBand trip={EXAMPLE} title="Example of a trip" note="139.0 km, from km 12 to km 151" aria-label="Example of a trip" />
            <ol className={styles.steps}>
                <li><span>1</span>GPS shows which tolled highway your vehicle is on and how far it drives.</li>
                <li><span>2</span>The toll is the distance times the price per kilometre of that highway.</li>
                <li><span>3</span>On the 1st you get the bill for last month. It is paid from your wallet.</li>
            </ol>
        </div>
    );
}

function LoginForm({ forAdmin, setUserRole }) {
    const [email, setEmail] = useState('');
    const [password, setPassword] = useState('');
    const [busy, setBusy] = useState(false);
    const [problem, setProblem] = useState('');

    const logIn = async (withEmail, withPassword) => {
        setProblem('');
        setBusy(true);
        try {
            const { role } = await login(withEmail.trim(), withPassword);
            if (forAdmin && role !== 'admin') {
                await logout();
                setProblem('This account is not an admin. Choose User above to log in with it.');
            } else {
                setUserRole(role); // App now shows the first page of this role
                return;
            }
        } catch (err) {
            setProblem(err.message);
        }
        setBusy(false);
    };

    return (
        <>
            <h2 id="login">{forAdmin ? 'Admin login' : 'User login'}</h2>
            {problem && <p role="alert" className={styles.problem}>{problem}</p>}
            <DemoLogin role={forAdmin ? 'admin' : 'user'} busy={busy} logIn={logIn} />
            <form className={styles.form} onSubmit={(e) => { e.preventDefault(); logIn(email, password); }}>
                <Field label="Email" type="email" name="email" autoComplete="username" required disabled={busy}
                    value={email} onChange={(e) => setEmail(e.target.value)} />
                <Field label="Password" type="password" name="password" autoComplete="current-password" required disabled={busy}
                    value={password} onChange={(e) => setPassword(e.target.value)} />
                <Button type="submit" disabled={busy}>{busy ? 'Logging in…' : 'Log in'}</Button>
            </form>
            <div className={styles.links}>
                <Link to="/set-password">Forgot password?</Link>
                {!forAdmin && <Link to="/register">Create an account</Link>}
            </div>
            {!forAdmin && (
                <p className={styles.text}>
                    Did you log in with your phone number before? <Link to="/set-password">Set a password first</Link>
                </p>
            )}
        </>
    );
}

/** Only the demo has public logins. Otherwise the server sends nothing and nothing is shown. */
function DemoLogin({ role, busy, logIn }) {
    const { data } = useQuery({ queryKey: ['demo-logins'], queryFn: () => getRequest('/auth/demo'), staleTime: Infinity, retry: false });
    const account = (data || []).find((a) => a.role === role);
    if (!account) return null;
    return (
        <div className={styles.demo}>
            <p>This is a demo with sample data.</p>
            <dl>
                <dt>Email</dt><dd>{account.email}</dd>
                <dt>Password</dt><dd>{account.password}</dd>
            </dl>
            <Button kind="highlight" disabled={busy} onClick={() => logIn(account.email, account.password)}>
                Log in as demo {role}
            </Button>
        </div>
    );
}
