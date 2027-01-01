import styles from './Facts.module.css';

/** Names and values below each other: [['Balance now', '₹120.00'], …]. Empty entries are left out. */
export default function Facts({ facts }) {
    return (
        <dl className={styles.facts}>
            {facts.filter(Boolean).map(([name, value]) => <div key={name}><dt>{name}</dt><dd>{value}</dd></div>)}
        </dl>
    );
}
