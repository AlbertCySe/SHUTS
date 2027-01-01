import { plateText } from './format';
import styles from './Plate.module.css';

/** A vehicle number as on its plate */
export default function Plate({ number }) {
    return (
        <span className={styles.plate}>
            <span aria-hidden="true" className={styles.country}>IND</span>
            <span className={styles.number}>{plateText(number)}</span>
        </span>
    );
}
