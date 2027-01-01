import { day, finds, km, monthName, nearDay, onDay, plateLine, rupees, shortHighway } from '../ui/format';

const DAY = 24 * 60 * 60 * 1000;

const PROBLEMS = ['OVERDUE', 'LOW', 'LATER', 'FAILED'];

/** The filters. Duplicates come from an old version, so most months have none. */
export const filtersFor = (bills) => [
    { value: '', label: 'All' },
    { value: 'PAID', label: 'Paid' },
    { value: 'SOON', label: 'Paid soon' },
    { value: 'PROBLEM', label: 'Payment problem' },
    ...(bills.some((bill) => bill.kind === 'DUPLICATE') ? [{ value: 'DUPLICATE', label: 'Duplicates' }] : []),
].map((filter) => ({ ...filter, count: bills.filter((bill) => matches(bill, filter.value)).length }));

export const matches = (bill, filter, find = '') => finds(bill.who, find)
    && (!filter || bill.kind === filter || (filter === 'PROBLEM' && PROBLEMS.includes(bill.kind)));

/** Whole paise, because 0.3 - 0.1 is not exactly 0.2 */
const minus = (a, b) => Math.round((a - b) * 100) / 100;

function kindOf({ status, duplicate, paysAt, tried }, missing) {
    if (status === 'VOID' || status === 'PAID') return status;
    if (duplicate) return 'DUPLICATE';
    if (status === 'OVERDUE') return 'OVERDUE';
    if (paysAt) return 'SOON';
    if (missing > 0) return 'LOW';
    return tried ? 'FAILED' : 'LATER';
}

/** What the list says, and the sentence about it below the facts */
function words(kind, { paysAt, paidAt }, who, missing) {
    const when = paysAt && nearDay(paysAt);
    return {
        VOID: ['Cancelled', 'It repeated trips from another bill.'],
        PAID: ['Paid', paidAt ? `Paid from the wallet ${onDay(paidAt)}.` : 'This bill is paid.'],
        DUPLICATE: ['Duplicate', 'These trips are already on another bill, so this one is never collected.'],
        OVERDUE: ['Overdue', missing > 0 ? 'The wallet does not hold enough money.' : `The wallet holds enough money by now, but ${who} has not paid.`],
        SOON: [when === 'today' ? 'Paid later today' : `Paid ${when}`, `The wallet pays this by itself ${when === 'tomorrow' ? `tomorrow, ${day(paysAt)}` : when}.`],
        LOW: ['Wallet too low', 'The wallet does not hold enough money.'],
        // The wallet holds enough for this bill alone
        LATER: ['Wallet too low', `The wallet pays earlier bills of ${who} first. After that, it does not hold enough for this one.`],
        FAILED: ['Not paid yet', `The wallet was too low for the automatic payment. It holds enough money by now, but ${who} has not paid.`],
    }[kind];
}

/** Everything the page shows about a bill */
export function describe(bill) {
    const { billId, userId, userName, vehicleNumber, month, amount, balance, dueDate, remindedAt, highways } = bill;
    const who = userName ?? 'Deleted user';
    const missing = minus(amount, balance);
    const kind = kindOf(bill, missing);
    const open = PROBLEMS.includes(kind) || kind === 'SOON';
    const [status, effect] = words(kind, bill, who, missing);
    const roads = highways.length === 1 ? shortHighway(highways[0].highwayName) : `${highways.length} highways`;
    return {
        key: String(billId), billId, userId, who, month, kind, status, value: amount,
        known: Boolean(userName), amount: rupees(amount), wallet: rupees(balance), problem: PROBLEMS.includes(kind),
        sub: [vehicleNumber && plateLine(vehicleNumber), highways.length > 0 && roads].filter(Boolean).join(', ') || 'No trips of its own',
        effect: `${effect}${open && remindedAt ? ` A reminder was sent ${onDay(remindedAt)}.` : ''}`,
        facts: [
            ...highways.map((part) => [`${shortHighway(part.highwayName)}, ${km(part.km)}`, rupees(part.amount)]),
            vehicleNumber && ['Vehicle', plateLine(vehicleNumber)],
            ['Wallet balance', rupees(balance)],
            open && missing > 0 && ['Missing', rupees(missing), true],
            open && [kind === 'OVERDUE' ? 'Overdue since' : 'Due', day(dueDate), kind === 'OVERDUE'],
        ],
        canCollect: open && missing <= 0,
        // The backend sends at most one a day
        canRemind: PROBLEMS.includes(kind) && Boolean(userName) && !(Date.now() - new Date(remindedAt ?? 0) < DAY),
    };
}

/** The sums at the top, without bills that are never collected */
export function totalsOf(bills) {
    const sum = (some) => rupees(some.reduce((all, bill) => all + bill.value, 0));
    const real = bills.filter((bill) => bill.kind !== 'DUPLICATE' && bill.kind !== 'VOID');
    return [
        ['All bills', sum(real)],
        ['Paid', sum(real.filter((bill) => bill.kind === 'PAID'))],
        ['Not paid yet', sum(real.filter((bill) => bill.kind !== 'PAID'))],
    ];
}

const LINES = 8;

/** The bills that would be created, as facts, with everything after the first ones in one line */
export function preview(unbilled, perVehicle) {
    const bills = unbilled.flatMap(({ userName, amount, vehicles }) => {
        const who = userName ?? 'Deleted user';
        return perVehicle ? vehicles.map((vehicle) => [`${who}, ${vehicle.number ? plateLine(vehicle.number) : 'deleted vehicle'}`, vehicle.amount]) : [[who, amount]];
    });
    const sum = (some) => rupees(some.reduce((all, [, amount]) => all + amount, 0));
    const shown = bills.length > LINES + 1 ? bills.slice(0, LINES) : bills;
    const rest = bills.slice(shown.length);
    return {
        count: bills.length,
        facts: [
            ...shown.map(([name, amount]) => [name, rupees(amount)]),
            rest.length > 0 && [`${rest.length} more`, sum(rest)],
            bills.length > 1 && ['Together', sum(bills)],
        ],
    };
}

export const billCount = (number) => `${number} ${number === 1 ? 'bill' : 'bills'}`;

/** What to say after creating bills */
export function created(month, answer) {
    const done = answer.created === 0 ? `No new bills for ${monthName(month)}.`
        : `${billCount(answer.created)} created${answer.created === 1 ? ' for' : ', together'} ${rupees(answer.amount)}.`;
    return answer.failed > 0 ? `${done} ${answer.failed} could not be created. The reason is in the log of the backend.` : done;
}

export const isMonth = (text) => /^\d{4}-(0[1-9]|1[0-2])$/.test(text ?? '');

