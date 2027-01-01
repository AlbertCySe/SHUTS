import { useState } from 'react';
import { Link } from 'react-router-dom';
import { postRequest } from '../services/api';
import Button from '../ui/Button';
import Field from '../ui/Field';
import styles from './Guest.module.css';

export default function Register() {
    const [form, setForm] = useState({ name: '', email: '', phoneNumber: '', password: '' });
    const [busy, setBusy] = useState(false);
    const [problem, setProblem] = useState('');
    const [welcome, setWelcome] = useState('');

    const field = (name) => ({
        name, required: true, disabled: busy, value: form[name],
        onChange: (e) => setForm({ ...form, [name]: e.target.value }),
    });

    const submit = async (e) => {
        e.preventDefault();
        setProblem('');
        setBusy(true);
        try {
            const user = await postRequest('/auth/register', form);
            setWelcome(`Welcome ${user.name}! Your account is ready.`);
        } catch (err) {
            setProblem(err.response?.data?.message || 'The account could not be created because the server does not answer. Try again in a moment.');
        } finally {
            setBusy(false);
        }
    };

    return (
        <div className={styles.single}>
            <section className={styles.card}>
                <h1>Create an account</h1>
                {welcome ? (
                    <>
                        <p role="status" className={styles.success}>{welcome}</p>
                        <div className={styles.form}><Button to="/login">Log in</Button></div>
                    </>
                ) : (
                    <>
                        {problem && <p role="alert" className={styles.problem}>{problem}</p>}
                        <form className={styles.form} onSubmit={submit}>
                            <Field label="Full name" autoComplete="name" {...field('name')} />
                            <Field label="Email" type="email" autoComplete="email" {...field('email')} />
                            <Field label="Mobile number" type="tel" autoComplete="tel" {...field('phoneNumber')} />
                            <Field label="Password" type="password" autoComplete="new-password" hint="At least 8 characters" {...field('password')} />
                            <Button type="submit" disabled={busy}>{busy ? 'Creating account…' : 'Create account'}</Button>
                        </form>
                        <div className={styles.links}><Link to="/login">I already have an account</Link></div>
                    </>
                )}
            </section>
        </div>
    );
}
