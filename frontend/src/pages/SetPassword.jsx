import { useState } from 'react';
import { Link } from 'react-router-dom';
import { postRequest } from '../services/api';
import Button from '../ui/Button';
import Field from '../ui/Field';
import styles from './Guest.module.css';

/** With a link (/set-password#token): choose a password. Without one: ask for a link by email. */
export default function SetPassword() {
    const [token] = useState(() => window.location.hash.slice(1));
    const [value, setValue] = useState('');
    const [busy, setBusy] = useState(false);
    const [problem, setProblem] = useState('');
    const [done, setDone] = useState('');

    const submit = async (e) => {
        e.preventDefault();
        setProblem('');
        setBusy(true);
        try {
            const result = token
                ? await postRequest('/auth/set-password', { token, password: value })
                : await postRequest('/auth/forgot-password', { email: value });
            setDone(result.message);
        } catch (err) {
            setProblem(err.response?.data?.message || 'The server does not answer. Try again in a moment.');
        } finally {
            setBusy(false);
        }
    };

    const input = { required: true, disabled: busy, value, onChange: (e) => setValue(e.target.value) };

    return (
        <div className={styles.single}>
            <section className={styles.card}>
                <h1>{token ? 'Set your password' : 'Get a password link'}</h1>
                {problem && <p role="alert" className={styles.problem}>{problem}</p>}
                {done ? <p role="status" className={styles.success}>{done}</p> : (
                    <form className={styles.form} onSubmit={submit}>
                        {token
                            ? <Field label="New password" type="password" name="password" autoComplete="new-password" hint="At least 8 characters" {...input} />
                            : <Field label="Email" type="email" name="email" autoComplete="email" hint="We send the link to this address." {...input} />}
                        <Button type="submit" disabled={busy}>{busy ? 'Please wait…' : token ? 'Save password' : 'Send link'}</Button>
                    </form>
                )}
                <div className={styles.links}><Link to="/login">Back to login</Link></div>
            </section>
        </div>
    );
}
