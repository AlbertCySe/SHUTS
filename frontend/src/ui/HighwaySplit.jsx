import { km, rupees } from './format';
import styles from './HighwaySplit.module.css';

/** Which highway cost how much. The bar shows their shares; from three highways on, a colour marks each line. */
export default function HighwaySplit({ trips }) {
    const byName = new Map();
    trips.forEach((trip) => {
        const highway = byName.get(trip.highwayName) ?? { name: trip.highwayName, km: 0, cost: 0 };
        highway.km += trip.distanceKm;
        highway.cost += trip.distanceKm * trip.ratePerKm;
        byName.set(trip.highwayName, highway);
    });
    const highways = [...byName.values()].sort((a, b) => b.cost - a.cost);
    const line = (highway) => (
        <div key={highway.name} className={styles.line}>
            <span>{highways.length > 2 && <i aria-hidden="true" />}{highway.name}, {km(highway.km)}</span>
            <span>{rupees(highway.cost)}</span>
        </div>
    );
    return (
        <div className={styles.split}>
            {highways.slice(0, 1).map(line)}
            {highways.length > 1 && (
                <div aria-hidden="true" className={styles.bar}>
                    {highways.map((highway) => <div key={highway.name} style={{ flexGrow: highway.cost }} />)}
                </div>
            )}
            {highways.slice(1).map(line)}
        </div>
    );
}
