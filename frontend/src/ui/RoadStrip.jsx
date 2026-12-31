import VehicleIcon, { VehicleFromAbove } from './VehicleIcon';
import styles from './RoadStrip.module.css';

/**
 * A trip drawn on its road. The left stone is where the vehicle entered, the right one the end of the road,
 * and the vehicle stands where it left or is now. `live` draws the road itself, for a vehicle that is driving.
 * Old trips without a known place are not drawn.
 */
export default function RoadStrip({ trip, live = false }) {
    if (trip.fromKm == null || trip.toKm == null) return null;

    const rest = trip.roadKm - trip.fromKm;
    const share = rest > 0 ? Math.min(1, Math.max(0, (trip.toKm - trip.fromKm) / rest)) : 1;
    const [from, to, end] = [trip.fromKm, trip.toKm, trip.roadKm].map(Math.round);
    const label = live ? `Entered at kilometre ${from}, now at kilometre ${to} of ${end}`
        : `Kilometre ${from} to ${to} of ${end}`;

    return (
        <div role="img" aria-label={label} className={live ? `${styles.strip} ${styles.live}` : styles.strip} style={{ '--share': share.toFixed(4) }}>
            <div className={styles.stones}>
                <Stone km={from} />
                {!live && (
                    <span className={styles.vehicle} data-label={share > 0.6 ? 'left' : 'right'}>
                        <VehicleIcon type={trip.vehicleType} />
                        <span className={styles.place}>km {to}</span>
                    </span>
                )}
                <Stone km={end} />
            </div>
            {live ? (
                <div className={styles.road}>
                    <div className={styles.lane}>
                        <div className={styles.driven} />
                        <div className={styles.car}><VehicleFromAbove type={trip.vehicleType} /></div>
                    </div>
                </div>
            ) : <div className={styles.track}><div className={styles.driven} /></div>}
        </div>
    );
}

/** A kilometre stone as on Indian national highways: yellow on top */
function Stone({ km }) {
    return <span className={styles.stone}>{km}</span>;
}
