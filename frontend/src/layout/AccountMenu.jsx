import { useState } from 'react';
import { Link } from 'react-router-dom';
import { getSession } from '../services/auth';
import Popover from '../ui/Popover';
import styles from './AccountMenu.module.css';

const initials = (name) => name.trim().split(/\s+/).slice(0, 2).map((word) => word[0]).join('').toUpperCase();

export default function AccountMenu({ onLogout }) {
    const [problem, setProblem] = useState('');
    const { name = '', email } = getSession() || {};

    const logOut = () => {
        setProblem('');
        onLogout().catch(() => setProblem('Could not log out because the server does not answer. Try again in a moment.'));
    };

    return (
        <Popover label="Your account" title="Your account" onOpen={() => setProblem('')}
            button={<span className={styles.initials}>{initials(name)}</span>}>
            <div className={styles.person}>
                <strong>{name}</strong>
                <span>{email}</span>
            </div>
            <Link to="/users" className={styles.item}>Profile</Link>
            <button type="button" className={styles.item} onClick={logOut}>Log out</button>
            {problem && <p role="alert" className={styles.problem}>{problem}</p>}
        </Popover>
    );
}
