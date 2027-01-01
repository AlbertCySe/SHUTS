import Button from '../ui/Button';
import styles from './AdminDetails.module.css';

/** What went wrong, and the buttons of a form next to the list */
export default function FormEnd({ busy, problem, label, onCancel }) {
    return (
        <>
            {problem && <p role="alert" className={styles.problem}>{problem}</p>}
            <div className={styles.buttons}>
                <Button type="submit" disabled={busy}>{label}</Button>
                <Button kind="quiet" disabled={busy} onClick={onCancel}>Cancel</Button>
            </div>
        </>
    );
}
