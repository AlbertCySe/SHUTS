import { Link } from 'react-router-dom';
import { getSession } from '../services/auth';
import { useProfile } from '../services/queries';
import Popover from '../ui/Popover';
import useLogOut from './useLogOut';
import styles from './AccountMenu.module.css';

const initials = (name) => name.trim().split(/\s+/).slice(0, 2).map((word) => word[0]).join('').toUpperCase();

export default function AccountMenu({ onLogout }) {
    const { logOut, problem, reset } = useLogOut(onLogout);
    const session = getSession();
    const profile = useProfile(session?.userId);
    // The session keeps the name from the login, which an approved request may have changed
    const { name = '', email } = profile.data ?? session ?? {};

    return (
        <Popover label="Your account" title="Your account" onOpen={reset}
            button={<span className={styles.initials}>{initials(name)}</span>}>
            <div className={styles.person}>
                <strong>{name}</strong>
                <span>{email}</span>
            </div>
            <Link to="/profile" className={styles.item}>Profile</Link>
            <button type="button" className={styles.item} onClick={logOut}>Log out</button>
            {problem && <p role="alert" className={styles.problem}>{problem}</p>}
        </Popover>
    );
}
