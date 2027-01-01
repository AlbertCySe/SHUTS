import { TYPES } from '../services/vehicles';
import Field from './Field';
import styles from './VehicleFields.module.css';

/** Spaces do not matter, the backend removes them */
export function NumberField({ className = '', ...props }) {
    return (
        <Field label="Vehicle number" name="number" required maxLength={20} autoComplete="off" autoCapitalize="characters"
            spellCheck={false} className={`${styles.number} ${className}`} {...props} />
    );
}

/** Car, bike, truck or bus */
export function TypeButtons({ value, onChange }) {
    return (
        <div role="group" aria-label="Type" className={styles.types}>
            {Object.entries(TYPES).map(([type, label]) => (
                <button key={type} type="button" aria-pressed={type === value} onClick={() => onChange(type)}>{label}</button>
            ))}
        </div>
    );
}
