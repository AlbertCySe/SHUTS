import RoadStrip from './RoadStrip';
import { rupees } from './format';
import styles from './RoadBand.module.css';

/** A dark band with a trip seen from above: `title` and price at the top, `note` and rate below the road */
export default function RoadBand({ trip, title, note, ...rest }) {
    return (
        <section className={styles.band} {...rest}>
            <div className={styles.row}>
                <div>
                    <h2>{title}</h2>
                    <p>{trip.highwayName}</p>
                </div>
                <strong>{rupees(trip.amount)}</strong>
            </div>
            <RoadStrip trip={trip} live />
            <div className={styles.row}>
                <p>{note}</p>
                <p>{rupees(trip.ratePerKm)} per km</p>
            </div>
        </section>
    );
}
