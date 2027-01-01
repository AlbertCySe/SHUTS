import { useId, useState } from 'react';
import styles from './Field.module.css';

/** A labelled input. Passwords get a button to show what was typed. */
export default function Field({ label, hint, type = 'text', ...input }) {
    const id = useId();
    const [visible, setVisible] = useState(false);
    const secret = type === 'password';
    return (
        <div className={styles.field}>
            <label htmlFor={id}>{label}</label>
            <div className={styles.box}>
                <input id={id} type={secret && visible ? 'text' : type} aria-describedby={hint ? `${id}-hint` : undefined}
                    className={secret ? styles.secret : undefined} {...input} />
                {secret && (
                    <button type="button" aria-pressed={visible} aria-label="Show password" onClick={() => setVisible(!visible)}>
                        {visible ? 'Hide' : 'Show'}
                    </button>
                )}
            </div>
            {hint && <p id={`${id}-hint`}>{hint}</p>}
        </div>
    );
}
