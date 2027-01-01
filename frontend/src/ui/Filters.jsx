import styles from './Filters.module.css';

/** Buttons that narrow down a list. options: [{ value, label, count }], without `count` while it is not known */
export default function Filters({ label, options, value, onChange }) {
    return (
        <div role="group" aria-label={label} className={styles.filters}>
            {options.map((option) => (
                <button key={option.value} type="button" aria-pressed={option.value === value} onClick={() => onChange(option.value)}>
                    {option.label} {option.count}
                </button>
            ))}
        </div>
    );
}
