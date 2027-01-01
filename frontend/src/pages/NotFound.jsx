import Button from '../ui/Button';
import styles from './NotFound.module.css';

/** For an address that does not exist, in the frame of whoever is logged in */
export default function NotFound() {
    return (
        <div className={styles.page}>
            <h1>Page not found</h1>
            <p>There is nothing at this address.</p>
            <Button to="/">Go to the start page</Button>
        </div>
    );
}
