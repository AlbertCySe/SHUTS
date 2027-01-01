import Button from './Button';
import styles from './NoTrips.module.css';

export default function NoTrips({ hasVehicle }) {
    if (hasVehicle) return <p className={styles.text}>No trips yet. A trip appears here as soon as a vehicle drives on a tolled highway.</p>;
    return (
        <div className={styles.start}>
            <p className={styles.text}>Add your vehicle first. After an admin approves it, your trips appear here.</p>
            <Button to="/vehicles?add">Add vehicle</Button>
        </div>
    );
}
