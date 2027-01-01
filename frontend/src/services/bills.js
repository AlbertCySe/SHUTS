import { day, monthName, relativeDay, thisMonth } from '../ui/format';

const DAY = 24 * 60 * 60 * 1000;

/** Still has to be paid */
export const isUnpaid = (bill) => bill.status === 'PENDING' || bill.status === 'OVERDUE';

export const total = (bills) => bills.reduce((sum, bill) => sum + bill.totalAmount, 0);

export const billName = (bill) => `${monthName(bill.billMonth)} bill`;

/** When an unpaid bill is paid. The backend tries once to take it from the wallet, 24 hours after creating it. */
export function paymentNote(bill, balance) {
    if (bill.status === 'OVERDUE') return `Overdue since ${day(bill.dueDate)}`;
    if (!bill.autoDeductAttempted && balance >= bill.totalAmount) {
        return `Paid from your wallet ${relativeDay(new Date(bill.createdAt).getTime() + DAY)}`;
    }
    return `Due ${day(bill.dueDate)}`;
}

/** What became of the trips of a month. There can be one bill for everything or one for each vehicle. */
export function monthNote(month, bills, balance) {
    if (month === thisMonth()) return 'So far, not billed yet';
    const billed = bills.filter((bill) => bill.billMonth === month && bill.status !== 'VOID');
    if (billed.length === 0) return 'Not billed yet';
    const unpaid = billed.filter(isUnpaid);
    if (unpaid.length === 0) return 'Paid';
    return billed.length === 1 ? paymentNote(unpaid[0], balance) : `${unpaid.length} of ${billed.length} bills not paid yet`;
}
