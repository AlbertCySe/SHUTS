import { useId } from 'react';
import styles from './AdminPage.module.css';

/**
 * Title, search field, main button (`action`), `summary` and filters of an admin page, and a line about what was just done.
 * Only the title is needed.
 * Below that, `children`: a list and, on wide screens, next to it what was picked (see WIDE).
 */
export default function AdminPage({ title, search, action, summary, filters, done, problem, children }) {
    const id = useId();
    return (
        <div className={styles.page}>
            <div className={styles.head}>
                <h1>{title}</h1>
                <div className={styles.tools}>
                    {search && (
                        <>
                            <label htmlFor={id} className="visually-hidden">{search.label}</label>
                            <input id={id} type="search" placeholder={search.label} value={search.value} onChange={(e) => search.onChange(e.target.value)} />
                        </>
                    )}
                    {action}
                </div>
            </div>
            {summary}
            {filters && <div className={styles.filters}>{filters}</div>}
            <p role="status" className={styles.done}>{done}</p>
            {problem && <p role="alert" className={styles.problem}>{problem}</p>}
            <div className={styles.split}>{children}</div>
        </div>
    );
}

/** From here on there is room for a list and the picked entry. Also in AdminPage.module.css. */
export const WIDE = '(min-width: 1060px)';

/** The picked entry next to the list */
export function Picked({ label, children }) {
    return <section aria-label={label} className={styles.picked}>{children}</section>;
}
