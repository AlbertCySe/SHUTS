import { monthAndYear, monthName, phoneText, plateLine, rupees } from '../ui/format';
import { ASKED, byStatus, TYPES } from './vehicles';

/** The filters. Everyone else is fine. */
export const STATES = [
    { value: 'OVERDUE', label: 'Bill overdue' },
    { value: 'LOW', label: 'Wallet too low' },
    { value: 'BLOCKED', label: 'Blocked' },
];

/** What an admin should know about a vehicle, or its type if there is nothing */
function vehicleNote({ type, status, driving, gpsProblem, requested }) {
    if (requested === 'ADD') return 'Waiting for approval';
    if (requested === 'ACTIVATE') return 'Wants to use it again';
    if (requested) return ASKED[requested];
    if (gpsProblem) return 'GPS problem';
    if (status === 'SCRAPPED') return 'Scrapped';
    if (status === 'INACTIVE') return 'Paused';
    return driving ? 'Driving now' : TYPES[type];
}

/** One line for each month, because there can be a bill for each vehicle */
function billFacts(unpaid, low) {
    const sums = new Map();
    unpaid.forEach(({ month, amount, overdue }) => {
        const name = `${monthName(month)} bill${overdue ? ', overdue' : ''}`;
        sums.set(name, { sum: (sums.get(name)?.sum ?? 0) + amount, problem: overdue || low });
    });
    return [...sums].map(([name, { sum, problem }]) => [name, rupees(sum), problem]);
}

/** Everything the page shows about an entry of GET /admin/users */
export function describe(user) {
    const { userId, name, email, phoneNumber, createdAt, blocked, hasPassword, balance, unpaid } = user;
    const low = unpaid.reduce((sum, bill) => sum + bill.amount, 0) > balance;
    const state = blocked ? 'BLOCKED' : unpaid.some((bill) => bill.overdue) ? 'OVERDUE' : low ? 'LOW' : '';
    const owned = user.vehicles.filter((vehicle) => vehicle.vehicleId).sort(byStatus);
    const added = user.vehicles.filter((vehicle) => !vehicle.vehicleId);
    return {
        key: String(userId), userId, name, email, phoneNumber, blocked, state,
        status: STATES.find((other) => other.value === state)?.label ?? 'All fine',
        wallet: rupees(balance),
        count: owned.filter((vehicle) => vehicle.status !== 'SCRAPPED').length,
        text: [name, email, phoneNumber, ...user.vehicles.map((vehicle) => vehicle.number)].join(' '),
        facts: [
            ['Email', email], ['Phone', phoneText(phoneNumber)], ['User since', monthAndYear(createdAt.slice(0, 7))],
            !hasPassword && ['Password', 'Not set yet'], ['Wallet balance', rupees(balance), balance < 0], ...billFacts(unpaid, low),
        ],
        vehicles: [...owned, ...added].map((vehicle) => ({ type: vehicle.type, number: plateLine(vehicle.number), note: vehicleNote(vehicle) })),
    };
}
