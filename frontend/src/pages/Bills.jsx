import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { postRequest, problemOf } from '../services/api';
import { getSession } from '../services/auth';
import { billName, billNote, billVehicle, billsAsCsv, isUnpaid, paidNote } from '../services/bills';
import { useBills, useRecharges, useTransactions, useTripsOfMonth, useVehicles, useWallet } from '../services/queries';
import useSend from '../services/useSend';
import Button from '../ui/Button';
import Dialog, { DialogButtons } from '../ui/Dialog';
import Failed from '../ui/Failed';
import { dayOrToday, monthName, rupees } from '../ui/format';
import HighwaySplit from '../ui/HighwaySplit';
import Lines from '../ui/Lines';
import styles from './Bills.module.css';

/** What is in the wallet, which bills are open, and what was paid before */
export default function Bills() {
    const userId = getSession()?.userId;
    const queryClient = useQueryClient();
    const wallet = useWallet(userId);
    const bills = useBills(userId);
    const vehicles = useVehicles(userId);
    const transactions = useTransactions(userId);
    const recharges = useRecharges(userId);
    const [askedId, setAskedId] = useState(null);
    const [justPaid, setJustPaid] = useState([]);

    const payment = useSend({
        mutationFn: (bill) => postRequest(`/bills/${bill.billId}/pay`, {}),
        onSuccess: (_, bill) => setJustPaid((ids) => [...ids, bill.billId]),
        // Also after a failure: the payment may have worked although the answer got lost
        onSettled: () => queryClient.invalidateQueries({ queryKey: ['user', userId] }),
    });

    const balance = wallet.data?.balance;
    const isOpen = (bill) => isUnpaid(bill) || justPaid.includes(bill.billId);
    const open = bills.data?.filter(isOpen).sort((a, b) => a.billMonth.localeCompare(b.billMonth) || a.billId - b.billId);
    const earlier = bills.data?.filter((bill) => !isOpen(bill)).sort((a, b) => b.billMonth.localeCompare(a.billMonth) || b.billId - a.billId);
    const asked = bills.data?.find((bill) => bill.billId === askedId && isUnpaid(bill) && !justPaid.includes(askedId));

    const ask = (bill) => {
        payment.reset();
        setAskedId(bill.billId);
    };

    return (
        <div className={styles.page}>
            <Failed queries={[wallet, bills, vehicles, transactions, recharges]} />
            <div className={styles.now}>
                <section aria-label="Wallet" className={styles.wallet}>
                    <div>
                        <h2>Wallet balance</h2>
                        <p>{wallet.data ? rupees(balance) : '₹ …'}</p>
                    </div>
                    <Button kind="highlight" to="/bills/add-money">Add money</Button>
                </section>
                {wallet.data && open?.map((bill) => (
                    <OpenBill key={bill.billId} bill={bill} balance={balance} paid={justPaid.includes(bill.billId)}
                        vehicle={billVehicle(bill, vehicles.data)} onPay={() => ask(bill)} />
                ))}
                {open?.length === 0 && (
                    <section aria-label="Open bills" className={styles.bill}>
                        <div>
                            <h2>Nothing to pay</h2>
                            <p className={styles.soft}>Your bill for a month comes on the 1st of the next one.</p>
                        </div>
                    </section>
                )}
            </div>
            <div className={styles.before}>
                <section aria-labelledby="earlier">
                    <div className={styles.head}>
                        <h2 id="earlier">Earlier bills</h2>
                        {bills.data?.length > 0 && (
                            <button type="button" onClick={() => download('shuts-bills.csv', billsAsCsv(bills.data, vehicles.data, transactions.data))}>Download</button>
                        )}
                    </div>
                    {earlier?.length === 0 && <p className={styles.none}>No earlier bills.</p>}
                    {earlier && <Lines lines={earlier.map((bill) => billLine(bill, vehicles.data, transactions.data))} />}
                </section>
                <section aria-labelledby="activity">
                    <div className={styles.head}><h2 id="activity">Wallet activity</h2></div>
                    {transactions.data && recharges.data && bills.data && <Activity transactions={transactions.data} recharges={recharges.data} bills={bills.data} />}
                </section>
            </div>
            {asked && (
                <Dialog title={`Pay ${rupees(asked.totalAmount)} from your wallet?`} onClose={() => { if (!payment.isPending) setAskedId(null); }}>
                    <dl className={styles.sums}>
                        <div><dt>Balance now</dt><dd>{rupees(balance)}</dd></div>
                        <div><dt>Balance afterwards</dt><dd>{rupees(balance - asked.totalAmount)}</dd></div>
                    </dl>
                    {payment.isError && <p role="alert" className={styles.problem}>{problemOf(payment.error)}</p>}
                    <DialogButtons>
                        <Button kind="quiet" disabled={payment.isPending} onClick={() => setAskedId(null)}>Not now</Button>
                        <Button disabled={payment.isPending} onClick={() => payment.mutate(asked)}>
                            {payment.isPending ? 'Paying…' : `Pay ${rupees(asked.totalAmount)}`}
                        </Button>
                    </DialogButtons>
                </Dialog>
            )}
        </div>
    );
}

function OpenBill({ bill, balance, paid, vehicle, onPay }) {
    const month = useTripsOfMonth(bill.userId, bill.billMonth);
    const trips = month.data?.filter((trip) => trip.billId === bill.billId);
    // The backend refuses to charge a bill without trips: it repeats another one
    const repeated = trips?.length === 0;
    const missing = bill.totalAmount - balance;
    const name = vehicle ? `${billName(bill)}, ${trips?.[0]?.vehicleNumber ?? vehicle}` : billName(bill);
    return (
        <section aria-label={name} className={styles.bill}>
            <div className={styles.amount}>
                <div>
                    <h2>{name}</h2>
                    {!repeated && (
                        <p className={bill.status === 'OVERDUE' && !paid ? styles.problem : styles.soft}>{paid ? 'Paid today' : billNote(bill, balance)}</p>
                    )}
                </div>
                <strong>{rupees(bill.totalAmount)}</strong>
            </div>
            {trips?.length > 0 && <HighwaySplit trips={trips} />}
            {repeated && <p className={styles.soft}>This bill repeats trips from another bill, so it is not charged. An admin has to check it first.</p>}
            {paid && <p role="status" className={styles.thanks}>Paid. Thank you!</p>}
            {!paid && trips?.length > 0 && missing <= 0 && <Button onClick={onPay}>Pay now</Button>}
            {!paid && trips?.length > 0 && missing > 0 && (
                <>
                    <p className={styles.problem}>{rupees(missing)} missing in your wallet</p>
                    <Button to={`/bills/add-money?amount=${missing.toFixed(2)}`}>Add money</Button>
                </>
            )}
        </section>
    );
}

function billLine(bill, vehicles, transactions) {
    const vehicle = billVehicle(bill, vehicles);
    const cancelled = bill.status === 'VOID';
    return {
        key: bill.billId,
        title: monthName(bill.billMonth) + (vehicle ? `, ${vehicle}` : ''),
        note: cancelled ? 'Cancelled, it repeated another bill' : paidNote(bill, transactions),
        value: rupees(bill.totalAmount),
        tone: cancelled ? 'off' : undefined,
    };
}

const MOVEMENTS = {
    OPENING: 'Balance before the list began',
    RECHARGE: 'Money added',
    TOP_UP: 'Added by an admin',
    SAMPLE: 'Sample money',
};

function Activity({ transactions, recharges, bills }) {
    const moved = transactions.map(({ id, type, reference, amount, createdAt }) => {
        const bill = type === 'BILL' && bills.find((other) => reference === `bill-${other.billId}`);
        return {
            key: `moved-${id}`, at: createdAt, title: bill ? billName(bill) : MOVEMENTS[type] ?? 'Toll bill', note: dayOrToday(createdAt),
            value: `${amount < 0 ? '−' : '+'}${rupees(Math.abs(amount))}`, tone: amount > 0 ? 'good' : undefined,
        };
    });
    // Approved requests are among the movements
    const asked = recharges.filter((request) => request.status !== 'APPROVED').map(({ requestId, status, amount, requestDate, adminNotes }) => {
        const waiting = status === 'PENDING';
        const reason = adminNotes ? `. “${adminNotes}”` : '';
        return {
            key: `asked-${requestId}`, at: requestDate, title: 'Money to add', waiting, tone: waiting ? 'waiting' : 'off', value: rupees(amount),
            note: waiting ? `${dayOrToday(requestDate)}, waiting for approval` : `${dayOrToday(requestDate)}, declined by an admin${reason}`,
        };
    });
    const lines = [...asked, ...moved].sort((a, b) => Boolean(b.waiting) - Boolean(a.waiting) || b.at.localeCompare(a.at));
    return lines.length > 0 ? <Lines lines={lines} /> : <p className={styles.none}>No money was added or paid yet.</p>;
}

function download(name, text) {
    // Excel needs the mark at the start to read ₹ correctly
    const url = URL.createObjectURL(new Blob(['\uFEFF', text], { type: 'text/csv;charset=utf-8' }));
    const link = Object.assign(document.createElement('a'), { href: url, download: name });
    link.click();
    URL.revokeObjectURL(url);
}
