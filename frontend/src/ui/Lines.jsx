import { useState } from 'react';
import Button from './Button';
import styles from './Lines.module.css';

const SHOWN = 6;

/** A list with a title, a note and a value on each line: { key, title, note, value, tone }. tone: good, waiting, problem or off. */
export default function Lines({ lines }) {
    const [all, setAll] = useState(false);
    return (
        <>
            <ul className={styles.lines}>
                {(all ? lines : lines.slice(0, SHOWN)).map(({ key, title, note, value, tone }) => (
                    <li key={key}>
                        <div>
                            <strong>{title}</strong>
                            <p>{note}</p>
                        </div>
                        <strong className={styles[tone]}>{value}</strong>
                    </li>
                ))}
            </ul>
            {!all && lines.length > SHOWN && (
                <div className={styles.more}><Button kind="quiet" onClick={() => setAll(true)}>Show all {lines.length}</Button></div>
            )}
        </>
    );
}
