import { useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { isUnpaid } from '../components/wallet/BillStatus';
import { getSession } from '../services/auth';
import { useBills, useLatestTrips, useMonthSoFar, useVehicles, useWallet } from '../services/queries';
import Button from '../ui/Button';
import { day, km, monthName, relativeDay, rupees } from '../ui/format';
import RoadStrip from '../ui/RoadStrip';
import styles from './UserHome.module.css';

const FINISHED_TRIPS = 2;
const DAY = 24 * 60 * 60 * 1000;

/** Answers three questions: what is my balance, what do I owe, where did I drive? */
export default function UserHome() {
    const userId = getSession()?.userId;
    const queryClient = useQueryClient();
    const wallet = useWallet(userId);
    const bills = useBills(userId);
    const trips = useLatestTrips(userId);
    const month = useMonthSoFar(userId);
    const vehicles = useVehicles(userId, { enabled: trips.data?.length === 0 });

    const unpaid = bills.data?.filter(isUnpaid);
    const driving = trips.data?.filter((trip) => !trip.leftAt) ?? [];
    const finished = trips.data?.filter((trip) => trip.leftAt).slice(0, FINISHED_TRIPS);
    const balance = wallet.data ? rupees(wallet.data.balance) : '₹ …';
    const failed = [wallet, bills, trips, month].some((query) => query.isError);

    return (
        <div className={styles.page}>
            <h1 className="visually-hidden">Home</h1>
            {failed && (
                <div role="alert" className={styles.failed}>
                    <p>The server does not answer, so this page may be out of date.</p>
                    <Button kind="quiet" onClick={() => queryClient.refetchQueries({ queryKey: ['user', userId], type: 'active' })}>Try again</Button>
                </div>
            )}
            <div className={styles.money}>
                <section aria-label="Wallet" className={styles.sign}>
                    <div className={styles.signBorder}>
                        <h2>Wallet balance</h2>
                        <p className={styles.balance} style={{ '--characters': balance.length }}>{balance}</p>
                        <div className={styles.signFoot}>
                            <p>{wallet.data && unpaid && walletNote(wallet.data.balance, unpaid)}</p>
                            <Button kind="highlight" to="/wallet-bills">Add money</Button>
                        </div>
                    </div>
                </section>
                {wallet.data && unpaid && <BillToPay unpaid={unpaid} balance={wallet.data.balance} />}
            </div>
            <div className={styles.trips}>
                {driving.map((trip) => <DrivingNow key={trip.id} trip={trip} />)}
                <section aria-labelledby="latest" className={styles.latest}>
                    <div className={styles.row}>
                        <h2 id="latest">Latest trips</h2>
                        {trips.data?.length > 0 && <Link to="/toll-history" className={styles.more}>All trips</Link>}
                    </div>
                    {month.data?.totalAmount > 0 && (
                        <p className={styles.soft}>
                            {monthName(month.data.month)} so far: {km(month.data.totalDistance)}, {rupees(month.data.totalAmount)}
                        </p>
                    )}
                    {finished?.map((trip) => <FinishedTrip key={trip.id} trip={trip} />)}
                    {trips.isPending && <p className={styles.soft}>Loading your trips…</p>}
                    {trips.data?.length === 0 && vehicles.data && <NoTrips hasVehicle={vehicles.data.length > 0} />}
                </section>
            </div>
        </div>
    );
}

const total = (bills) => bills.reduce((sum, bill) => sum + bill.totalAmount, 0);
const billName = (bill) => `${monthName(bill.billMonth)} bill`;

function walletNote(balance, unpaid) {
    if (unpaid.length === 0) return balance > 0 ? 'Ready for your next bill' : 'Your bills are paid from here';
    const target = unpaid.length === 1 ? `your ${billName(unpaid[0])}` : `your ${unpaid.length} bills`;
    const missing = total(unpaid) - balance;
    return missing > 0 ? `${rupees(missing)} missing for ${target}` : `Enough for ${target}`;
}

function BillToPay({ unpaid, balance }) {
    if (unpaid.length === 0) {
        return (
            <section aria-label="Bills" className={styles.bill}>
                <div>
                    <h2>Nothing to pay</h2>
                    <p className={styles.soft}>Your bill for a month comes on the 1st of the next one.</p>
                </div>
            </section>
        );
    }
    const overdue = unpaid.filter((bill) => bill.status === 'OVERDUE');
    const single = unpaid.length === 1;
    return (
        <section aria-label="Bills" className={styles.bill}>
            <div>
                <h2>{single ? billName(unpaid[0]) : `${unpaid.length} unpaid bills`}: {rupees(total(unpaid))}</h2>
                <p className={overdue.length ? styles.problem : styles.soft}>
                    {single ? paymentNote(unpaid[0], balance) : severalNote(unpaid, overdue)}
                </p>
            </div>
            <Button kind="quiet" to="/wallet-bills">{single ? 'Pay now' : 'See bills'}</Button>
        </section>
    );
}

/** The backend tries once to take a new bill from the wallet, 24 hours after creating it. */
function paymentNote(bill, balance) {
    if (bill.status === 'OVERDUE') return `Overdue since ${day(bill.dueDate)}`;
    if (!bill.autoDeductAttempted && balance >= bill.totalAmount) {
        return `Paid from your wallet ${relativeDay(new Date(bill.createdAt).getTime() + DAY)}`;
    }
    return `Due ${day(bill.dueDate)}`;
}

function severalNote(unpaid, overdue) {
    if (overdue.length) return overdue.length === 1 ? '1 of them is overdue' : `${overdue.length} of them are overdue`;
    return `The first is due ${day(unpaid.map((bill) => bill.dueDate).sort()[0])}`;
}

function DrivingNow({ trip }) {
    return (
        <section aria-label={`${trip.vehicleNumber} is driving now`} className={styles.driving}>
            <div className={styles.row}>
                <div>
                    <h2>Driving now: {trip.vehicleNumber}</h2>
                    <p>{trip.highwayName}</p>
                </div>
                <strong>{rupees(trip.amount)}</strong>
            </div>
            <RoadStrip trip={trip} live />
            <div className={styles.row}>
                <p>{km(trip.distanceKm)} so far{trip.toKm != null && `, now at km ${Math.round(trip.toKm)}`}</p>
                <p>{rupees(trip.ratePerKm)} per km</p>
            </div>
        </section>
    );
}

function FinishedTrip({ trip }) {
    return (
        <article className={styles.trip}>
            <div className={styles.row}>
                <h3>{trip.highwayName}</h3>
                <strong>{rupees(trip.amount)}</strong>
            </div>
            <RoadStrip trip={trip} />
            <p className={styles.soft}>{day(trip.enteredAt)}, {km(trip.distanceKm)} with {trip.vehicleNumber}</p>
        </article>
    );
}

function NoTrips({ hasVehicle }) {
    if (hasVehicle) return <p className={styles.soft}>No trips yet. A trip appears here as soon as a vehicle drives on a tolled highway.</p>;
    return (
        <div className={styles.start}>
            <p>Add your vehicle first. After an admin approves it, your trips appear here.</p>
            <Button to="/vehicles">Add vehicle</Button>
        </div>
    );
}
