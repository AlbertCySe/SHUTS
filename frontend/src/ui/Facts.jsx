import styles from './Facts.module.css';

/** Names and values below each other: [['Balance now', '₹120.00'], …]. Empty entries are left out. A third value `true` makes it red. */
export default function Facts({ facts }) {
    return (
        <dl className={styles.facts}>
            {facts.filter(Boolean).map(([name, value, problem]) => (
                <div key={name}><dt>{name}</dt><dd className={problem ? styles.problem : undefined}>{value}</dd></div>
            ))}
        </dl>
    );
}
