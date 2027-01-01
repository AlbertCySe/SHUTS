import { useState } from 'react';
import Button from './Button';
import styles from './PickTable.module.css';

const STEP = 50;

/**
 * A table in which one row can be picked. columns: the headings, as text or as { name, end } with `end` for the right
 * side. rows: { key, title, note, problem, cells }, where title and note are the first column and `problem` makes the
 * note red. Long lists are shown in steps.
 */
export default function PickTable({ columns, rows, picked, onPick }) {
    const [shown, setShown] = useState(STEP);
    const headings = columns.map((column) => (column.name ? column : { name: column }));
    const side = ({ end }) => (end ? styles.end : undefined);
    return (
        <div>
            <table className={columns.length > 3 ? `${styles.table} ${styles.many}` : styles.table}>
                <thead><tr>{headings.map((column) => <th key={column.name} scope="col" className={side(column)}>{column.name}</th>)}</tr></thead>
                <tbody>
                    {rows.slice(0, shown).map(({ key, title, note, problem, cells }) => (
                        <tr key={key} className={key === picked ? styles.picked : undefined}>
                            <th scope="row">
                                <button type="button" aria-pressed={key === picked} onClick={() => onPick(key)}>
                                    <strong>{title}</strong>
                                    <span className={problem ? styles.problem : undefined}>{note}</span>
                                </button>
                            </th>
                            {cells.map((cell, i) => <td key={headings[i + 1].name} className={side(headings[i + 1])}>{cell}</td>)}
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
