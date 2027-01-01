import { useState } from 'react';
import Button from './Button';
import styles from './PickTable.module.css';

const STEP = 50;

/**
 * A table in which one row can be picked. columns: the headings. rows: { key, title, note, problem, cells }, where
 * title and note are the first column and `problem` makes the note red. Long lists are shown in steps.
 */
export default function PickTable({ columns, rows, picked, onPick }) {
    const [shown, setShown] = useState(STEP);
    return (
        <div>
            <table className={styles.table}>
                <thead><tr>{columns.map((name) => <th key={name} scope="col">{name}</th>)}</tr></thead>
                <tbody>
                    {rows.slice(0, shown).map(({ key, title, note, problem, cells }) => (
                        <tr key={key} className={key === picked ? styles.picked : undefined}>
                            <th scope="row">
                                <button type="button" aria-pressed={key === picked} onClick={() => onPick(key)}>
                                    <strong>{title}</strong>
                                    <span className={problem ? styles.problem : undefined}>{note}</span>
                                </button>
                            </th>
                            {cells.map((cell, i) => <td key={columns[i + 1]}>{cell}</td>)}
                        </tr>
                    ))}
                </tbody>
            </table>
            {rows.length > shown && (
                <div className={styles.more}>
                    <Button kind="quiet" onClick={() => setShown(shown + STEP)}>Show {Math.min(STEP, rows.length - shown)} more</Button>
                </div>
            )}
        </div>
    );
}
