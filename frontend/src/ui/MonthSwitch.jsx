import Icon from './icons';
import { monthAndYear } from './format';
import styles from './MonthSwitch.module.css';

/** Steps through `months` ("2026-12", newest first). `month` may also be one that is not among them. */
export default function MonthSwitch({ month, months, onChange }) {
    const earlier = months.find((other) => other < month);
    const later = months.filter((other) => other > month).at(-1);
    return (
        <div className={styles.switch}>
            <button type="button" aria-label="Earlier month" disabled={!earlier} onClick={() => onChange(earlier)}><Icon name="left" /></button>
            <h2 aria-live="polite">{monthAndYear(month)}</h2>
            <button type="button" aria-label="Later month" disabled={!later} onClick={() => onChange(later)}><Icon name="right" /></button>
        </div>
    );
}
