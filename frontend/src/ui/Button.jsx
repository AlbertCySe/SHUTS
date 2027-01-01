import { Link } from 'react-router-dom';
import styles from './Button.module.css';

/** kind: main (green), quiet (outlined), danger (outlined in red) or highlight (yellow, for green signs). With `to` it is a link. */
export default function Button({ kind = 'main', to, ...rest }) {
    const className = `${styles.button} ${styles[kind]}`;
    return to ? <Link to={to} className={className} {...rest} /> : <button type="button" className={className} {...rest} />;
}
