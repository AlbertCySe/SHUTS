import { useSearchParams } from 'react-router-dom';
import { getSession } from '../services/auth';
import { monthNote } from '../services/bills';
import { useBills, useTransactions, useTripMonths, useTripsOfMonth, useVehicles, useWallet } from '../services/queries';
import Failed from '../ui/Failed';
import { km, monthAndYear, rupees, thisMonth, tripTime } from '../ui/format';
import HighwaySplit from '../ui/HighwaySplit';
import MonthSwitch from '../ui/MonthSwitch';
import NoTrips from '../ui/NoTrips';
import RoadStrip from '../ui/RoadStrip';
import styles from './Trips.module.css';

const MONTH = /^\d{4}-(0[1-9]|1[0-2])$/;

/** All trips of a month. Month and vehicle are in the address, so that Back and bookmarks work. */
export default function Trips() {
    const userId = getSession()?.userId;
    const [address, setAddress] = useSearchParams();
    const months = useTripMonths(userId);
    const vehicles = useVehicles(userId);
    const bills = useBills(userId);
    const wallet = useWallet(userId);
    const transactions = useTransactions(userId);

    const asked = address.get('month');
    const month = MONTH.test(asked) ? asked : months.data && (months.data[0] ?? thisMonth());
    const vehicle = address.get('vehicle');
    const trips = useTripsOfMonth(userId, month);

    const show = (change) => setAddress((now) => {
        Object.entries(change).forEach(([name, value]) => (value ? now.set(name, value) : now.delete(name)));
        return now;
    }, { replace: true });

    const problem = <Failed queries={[months, vehicles, bills, wallet, transactions, trips]} />;
    if (months.data?.length === 0) {
        return <div className={styles.page}>{problem}<div className={styles.empty}>{vehicles.data && <NoTrips hasVehicle={vehicles.data.length > 0} />}</div></div>;
    }
    if (!month) {
        return <div className={styles.page}>{problem}{months.isPending && <p className={styles.empty}>Loading your trips…</p>}</div>;
    }

    const numbers = [...new Set([
        ...(vehicles.data ?? []).filter((v) => v.status !== 'SCRAPPED').map((v) => v.vehicleNumber),
        ...(trips.data ?? []).map((trip) => trip.vehicleNumber),
        ...(vehicle ? [vehicle] : []),
    ])];
    const shown = trips.data?.filter((trip) => !vehicle || trip.vehicleNumber === vehicle);
    // Like a bill, which rounds the sum and not each trip
    const cost = shown?.reduce((sum, trip) => sum + trip.distanceKm * trip.ratePerKm, 0);
    const note = vehicle ? `With ${vehicle}`
        : shown?.length > 0 && bills.data && wallet.data && monthNote(month, bills.data, wallet.data.balance, transactions.data);

    return (
        <div className={styles.page}>
            {problem}
            <div className={styles.summary}>
                <section aria-label="Month" className={styles.month}>
                    <MonthSwitch month={month} months={months.data ?? []} onChange={(other) => show({ month: other })} />
                    <div className={styles.total}>
                        <strong>{shown ? rupees(cost) : '₹ …'}</strong>
                        <p>{note || '\u00a0'}</p>
                        {shown && <span>{km(shown.reduce((sum, trip) => sum + trip.distanceKm, 0))}</span>}
                    </div>
                </section>
                {numbers.length > 1 && (
                    <div role="group" aria-label="Vehicle" className={styles.vehicles}>
                        {[null, ...numbers].map((number) => (
                            <button key={number ?? 'all'} type="button" aria-pressed={number === vehicle} onClick={() => show({ vehicle: number })}>
                                {number ?? 'All'}
                            </button>
                        ))}
                    </div>
                )}
                {shown?.length > 0 && (
                    <section aria-labelledby="by-highway" className={styles.highways}>
                        <h2 id="by-highway">By highway</h2>
                        <HighwaySplit trips={shown} />
                    </section>
                )}
            </div>
            <section aria-label="Trips" className={styles.trips}>
                {shown?.map((trip) => <Trip key={trip.id} trip={trip} />)}
                {trips.isPending && <p className={styles.empty}>Loading your trips…</p>}
                {shown?.length === 0 && (
                    <p className={styles.empty}>
                        {vehicle ? `No trips with this vehicle in ${monthAndYear(month)}.` : `No trips in ${monthAndYear(month)}.`}
                    </p>
                )}
            </section>
        </div>
    );
}

function Trip({ trip }) {
    return (
        <article className={styles.trip}>
            <div className={styles.row}>
                <h3>{trip.highwayName}</h3>
                <strong>{rupees(trip.amount)}</strong>
            </div>
            <RoadStrip trip={trip} />
            <div className={`${styles.row} ${styles.details}`}>
                <p>{tripTime(trip)}<br />{trip.vehicleNumber}</p>
                <p>{km(trip.distanceKm)} × {rupees(trip.ratePerKm)}</p>
            </div>
        </article>
    );
}
