import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { describe } from '../services/adminVehicles';
import { isUnknown, useRoad, useVehicle } from '../services/queries';
import { alertWords } from '../services/requests';
import Button from '../ui/Button';
import Facts from '../ui/Facts';
import Failed from '../ui/Failed';
import { ago, dayAndTime, dayOrToday, km, monthName, rupees, shortHighway, since, thisMonth } from '../ui/format';
import Plate from '../ui/Plate';
import RoadMap from '../ui/RoadMap';
import RoadStrip from '../ui/RoadStrip';
import useMedia from '../ui/useMedia';
import styles from './AdminVehicle.module.css';

const STEP = 50;
/** The server sends no more than this */
const MOST = 1000;
const COLOURS = { DRIVING: styles.green, GPS: styles.red, WAITING: styles.amber };

/** One vehicle: where it is on the map, its trips, and its open alerts */
export default function AdminVehicle() {
    const { vehicleId } = useParams();
    return <Page key={vehicleId} vehicleId={vehicleId} />;
}

function Page({ vehicleId }) {
    const [shown, setShown] = useState(STEP);
    const details = useVehicle(vehicleId, shown);
    const route = details.data?.lastTrip;
    const road = useRoad(route?.highwayId);

    const back = (
        <Link to="/admin/vehicles" state={{ open: vehicleId }} aria-label="Back to all vehicles" className={styles.back}>
            <svg aria-hidden="true" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" strokeLinecap="round"><path d="M15 5l-7 7 7 7" /></svg>
        </Link>
    );
    if (!details.data) {
        const unknown = isUnknown(details.error);
        return (
            <div className={styles.page}>
                <div className={styles.head}>{back}<h1>{unknown ? 'Vehicle not found' : 'Vehicle'}</h1></div>
                {unknown ? <p className={styles.soft}>There is no such vehicle.</p> : <Failed queries={[details]} />}
                {details.isPending && <p className={styles.soft}>Loading the vehicle…</p>}
            </div>
        );
    }

    const { speedKmH, tollThisMonth, trips, highways } = details.data;
    const { alerts, lastSeen, kmThisMonth, driving } = details.data.vehicle;
    const vehicle = describe(details.data.vehicle);
    const [latest] = trips;
    const count = highways.reduce((sum, highway) => sum + highway.trips, 0);
    const speed = driving && speedKmH != null ? `, ${Math.round(speedKmH)} km/h` : '';
    return (
        <div className={styles.page}>
            <div className={styles.head}>
                {back}
                <h1 className={styles.plate}><Plate number={vehicle.plate} /></h1>
                <p className={`${styles.state} ${COLOURS[vehicle.kind] ?? styles.soft}`}>{vehicle.state}</p>
            </div>
            <Failed queries={[details, road]} />
            <div className={styles.split}>
                <div className={styles.column}>
                    {road.data ? (
                        <RoadMap name={route.highwayName} line={road.data.lines[0]} from={route.from} to={route.to} type={vehicle.vehicleType}
                            label={`Map: ${route.highwayName}${route.to ? `, the vehicle ${driving ? 'is' : 'was last'} at kilometre ${Math.round(latest.toKm)}` : ''}`} />
                    ) : (
                        <p className={styles.noMap}>{!route ? 'No trips yet, so there is no road to show.' : road.isError ? 'The map could not be loaded.' : 'Loading the map…'}</p>
                    )}
                    <section aria-labelledby="trips">
                        <h2 id="trips" className={styles.tableTitle}>Trips</h2>
                        {trips.length ? <Trips trips={trips} /> : <p className={`${styles.soft} ${styles.none}`}>This vehicle has not been on a tolled highway yet.</p>}
                        {trips.length < Math.min(count, MOST) && (
                            <div className={styles.more}>
                                <Button kind="quiet" disabled={details.isPlaceholderData} onClick={() => setShown(shown + STEP)}>
                                    {details.isPlaceholderData ? 'Loading…' : `Show ${Math.min(STEP, count - trips.length)} more`}
                                </Button>
                            </div>
                        )}
                    </section>
                </div>
                <div className={styles.column}>
                    <section aria-label="Vehicle" className={styles.card}>
                        {latest && (
                            <div>
                                <RoadStrip trip={latest} ground="var(--panel)" />
                                <p className={styles.caption}>{driving ? '' : 'Last on '}{latest.highwayName}{speed}</p>
                            </div>
                        )}
                        <Facts facts={[
                            ['Owner', vehicle.owner], ['Type', vehicle.type], ['Last seen', lastSeen ? ago(lastSeen) : 'Never'],
                            [`${monthName(thisMonth())} so far`, `${km(kmThisMonth)}, ${rupees(tollThisMonth)}`],
                        ]} />
                        {['WAITING', 'PAUSED', ''].includes(vehicle.kind) && <p>{vehicle.effect}</p>}
                        {vehicle.kind === 'WAITING' && <Button kind="quiet" to="/admin" state={{ open: vehicle.requestKey }}>Open request</Button>}
                    </section>
                    {count > 0 && (
                        <section aria-labelledby="by-highway" className={styles.card}>
                            <h2 id="by-highway">All trips so far</h2>
                            <Facts facts={[
                                ...highways.map((highway) => [shortHighway(highway.highwayName), km(highway.km)]),
                                highways.length > 1 && ['Together', km(highways.reduce((sum, highway) => sum + highway.km, 0))],
                            ]} />
                        </section>
                    )}
                    <section aria-labelledby="alerts" className={styles.card}>
                        <h2 id="alerts">Alerts</h2>
                        {alerts.length === 0 && <p className={styles.soft}>No open alerts for this vehicle.</p>}
                        {alerts.map((alert) => {
                            const [what, advice] = alertWords(alert.type);
                            return (
                                <div key={alert.id} className={styles.alert}>
                                    <h3>{what}</h3>
                                    <p>{alert.description} {advice}</p>
                                    <Button kind="quiet" to="/admin" state={{ open: `ALERT-${alert.id}` }}>Open alert</Button>
                                </div>
                            );
                        })}
                    </section>
                </div>
            </div>
        </div>
    );
}

/** "km 12 to 151, 21 Dec, 09:12" or "km 68 to 110, today since 09:40", without the kilometres if they are unknown */
function whenAndWhere({ fromKm, toKm, enteredAt, leftAt }) {
    const today = dayOrToday(enteredAt) === 'Today';
    const time = leftAt ? dayAndTime(enteredAt) : `${today ? 'Today ' : ''}${since(enteredAt)}`;
    return toKm == null ? time : `km ${Math.round(fromKm)} to ${Math.round(toKm)}, ${time.replace('Today', 'today')}`;
}

function Trips({ trips }) {
    const wide = useMedia('(min-width: 600px)');
    return (
        <table className={styles.trips}>
            <thead><tr><th scope="col">Trip</th><th scope="col">Distance</th>{wide && <th scope="col">Per km</th>}<th scope="col">Toll</th></tr></thead>
            <tbody>
                {trips.map((trip) => (
                    <tr key={trip.id}>
                        <th scope="row"><strong>{shortHighway(trip.highwayName)}</strong><span>{whenAndWhere(trip)}</span></th>
                        <td>{km(trip.distanceKm)}</td>{wide && <td>{rupees(trip.ratePerKm)}</td>}<td>{rupees(trip.amount)}</td>
                    </tr>
                ))}
            </tbody>
        </table>
    );
}
