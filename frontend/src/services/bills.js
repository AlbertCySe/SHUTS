import { day, dayOrToday, monthName, nearDay, thisMonth } from '../ui/format';

const DAY = 24 * 60 * 60 * 1000;

/** Still has to be paid */
export const isUnpaid = (bill) => bill.status === 'PENDING' || bill.status === 'OVERDUE';

export const total = (bills) => bills.reduce((sum, bill) => sum + bill.totalAmount, 0);

export const billName = (bill) => `${monthName(bill.billMonth)} bill`;

/** The vehicle a bill is for, or nothing when it covers all of them */
export const billVehicle = (bill, vehicles) => bill.vehicleId
    && (vehicles?.find((vehicle) => vehicle.vehicleId === bill.vehicleId)?.vehicleNumber ?? 'one vehicle');

/** The backend tries once to take a new bill from the wallet, 24 hours after creating it. Nothing if it will not work. */
const autoPayment = (bill, balance) => bill.status === 'PENDING' && !bill.autoDeductAttempted && balance >= bill.totalAmount
    && new Date(bill.createdAt).getTime() + DAY;

/** When an unpaid bill is paid, for a page that shows several other things */
export function paymentNote(bill, balance) {
    if (bill.status === 'OVERDUE') return `Overdue since ${day(bill.dueDate)}`;
    const auto = autoPayment(bill, balance);
    if (!auto) return `Due ${day(bill.dueDate)}`;
    const when = nearDay(auto);
    return `Paid from your wallet ${when === 'tomorrow' ? `tomorrow, ${day(auto)}` : when}`;
}

/** The same with the due date in every case, for the bill itself */
export function billNote(bill, balance) {
    const auto = autoPayment(bill, balance);
    return auto ? `Paid by itself ${nearDay(auto)}, due ${day(bill.dueDate)}` : paymentNote(bill, balance);
}

/** The time comes from the wallet, because a bill does not store it */
const paidAt = (bill, transactions) => transactions
    ?.find((entry) => entry.type === 'BILL' && entry.reference === `bill-${bill.billId}`)?.createdAt;

/** "Paid on 2 December" */
export function paidNote(bill, transactions) {
    const at = paidAt(bill, transactions);
    if (!at) return 'Paid';
    const when = dayOrToday(at);
    return when === 'Today' ? 'Paid today' : `Paid on ${when}`;
}

/** What became of the trips of a month. There can be one bill for everything or one for each vehicle. */
export function monthNote(month, bills, balance, transactions) {
    if (month === thisMonth()) return 'So far, not billed yet';
    const billed = bills.filter((bill) => bill.billMonth === month && bill.status !== 'VOID');
    if (billed.length === 0) return 'Not billed yet';
    const unpaid = billed.filter(isUnpaid);
    if (unpaid.length > 0 && billed.length > 1) return `${unpaid.length} of ${billed.length} bills not paid yet`;
    if (unpaid.length === 0) return billed.length === 1 ? paidNote(billed[0], transactions) : 'Paid';
    const auto = autoPayment(unpaid[0], balance);
    return auto ? `Paid from your wallet ${nearDay(auto)}` : paymentNote(unpaid[0], balance);
}

const STATUS = { PENDING: 'Not paid yet', OVERDUE: 'Overdue', PAID: 'Paid', VOID: 'Cancelled' };

/** All bills as a table for Excel and similar programs */
export function billsAsCsv(bills, vehicles, transactions) {
    const rows = bills.map((bill) => [
        bill.billId, bill.billMonth, billVehicle(bill, vehicles) || 'All vehicles', bill.totalDistance.toFixed(2),
        bill.totalAmount.toFixed(2), STATUS[bill.status], bill.dueDate, paidAt(bill, transactions)?.slice(0, 10),
    ]);
    return [['Bill', 'Month', 'Vehicle', 'Distance (km)', 'Amount (₹)', 'Status', 'Due', 'Paid on'], ...rows]
        .map((row) => row.map((value) => `"${String(value ?? '').replaceAll('"', '""')}"`).join(',')).join('\r\n');
}
