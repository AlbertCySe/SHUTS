import { day, dayAndTime, monthAndYear, phoneText, plateText, rupees } from '../ui/format';
import { postRequest, putRequest } from './api';
import { changeNames, changesOf } from './profile';

/** The filters, in the order of the list */
export const KINDS = [
    { value: 'RECHARGE', label: 'Recharges' },
    { value: 'VEHICLE', label: 'Vehicles' },
    { value: 'PROFILE', label: 'Profiles' },
    { value: 'ALERT', label: 'Alerts' },
    { value: 'PAYMENT', label: 'Failed payments' },
];

/** On one line, also where there is little room */
const plate = (number) => plateText(number).replaceAll(' ', '\u00a0');

const typeName = (type) => type && type[0].toUpperCase() + type.slice(1).toLowerCase();

/** The two answers to a request. `yes` and `no`: { label, send(note), done(answer) } */
const answers = (url, put, yes, done, declined) => {
    const send = (way) => (note) => (put ? putRequest : postRequest)(`${url}/${way}`, { adminNotes: note });
    return {
        yes: { label: yes, send: send('approve'), done },
        no: { label: 'Decline', send: send(put ? 'reject' : 'decline'), done: () => `Declined: ${declined}.` },
    };
};

function recharge(id, { amount, upiReference, balance }, who) {
    const what = `Add ${rupees(amount)}`;
    return {
        what, who, kindName: 'Recharge',
        facts: [['UPI reference', upiReference], ['Balance now', rupees(balance)], ['Balance afterwards', rupees(balance + amount)]],
        effect: 'Approve only after you find this payment in your UPI account.',
        ...answers(`/admin/wallets/recharge-requests/${id}`, false, `Approve ${rupees(amount)}`,
            (answer) => `${who} now has ${rupees(answer.balance)}.`, `${what}, ${who}`),
    };
}

/** What each request for a vehicle is called, what an approval does, and what to say afterwards */
const VEHICLE = {
    ADD: ({ number, who }) => [`Add ${number}`, `Tolls for this vehicle will be billed to ${who}.`, 'Approve vehicle', `${number} can be driven now.`],
    SELL: ({ number, who, buyer }) => [`Sell ${number}`, `Trips until today stay with ${who}. New trips are billed to ${buyer}.`, 'Approve sale', `${number} now belongs to ${buyer}.`],
    MODIFY: ({ number, newNumber }) => [`Change ${number}`, 'Earlier trips and bills stay as they are.', 'Approve change', `${newNumber ?? number} is changed.`],
    DEACTIVATE: ({ number }) => [`Pause ${number}`, 'Its trips are not charged while it is paused. You get an alert if it drives on a highway.', 'Approve pause', `${number} is paused.`],
    ACTIVATE: ({ number }) => [`Use ${number} again`, 'Its trips on tolled highways are charged from now on.', 'Approve', `${number} is in use again.`],
    SCRAP: ({ number }) => [`Scrap ${number}`, 'A scrapped vehicle cannot be used, sold or changed again.', 'Approve scrapping', `${number} is scrapped.`],
};

function vehicle(id, details, who) {
    const { type, vehicleNumber, vehicleType, newNumber, newType, reason, vehicles, newOwner, notBilled } = details;
    const adding = type === 'ADD';
    const number = adding ? plate(newNumber) : vehicleNumber ? plate(vehicleNumber) : 'a deleted vehicle';
    const wantedNumber = !adding && newNumber && newNumber !== vehicleNumber ? plate(newNumber) : undefined;
    const otherType = !adding && newType && vehicleType && newType.toUpperCase() !== vehicleType;
    const buyer = newOwner ?? 'someone without an account';
    const [what, effect, yes, done] = VEHICLE[type]({ number, newNumber: wantedNumber, who, buyer });
    return {
        what, who, kindName: 'Vehicle request', effect,
        facts: [
            wantedNumber && ['New number', wantedNumber],
            type === 'SELL' && ['New owner', buyer],
            otherType ? ['New type', `${typeName(newType)}, now ${typeName(vehicleType).toLowerCase()}`] : ['Type', typeName(adding ? newType : vehicleType) ?? 'Unknown'],
            adding && ['Vehicles so far', vehicles],
            type === 'SELL' && ['Not billed yet', rupees(notBilled)],
            reason?.trim() && ['Reason', reason],
        ],
        ...answers(`/vehicle-requests/${id}`, true, yes, () => done, `${what}, ${who}`),
    };
}

function profile(id, request, who) {
    const changes = changesOf(request);
    const names = changeNames(request);
    const what = names ? `New ${names}` : 'Nothing to change';
    const text = (key, value) => (key === 'phoneNumber' ? phoneText(value) : value);
    return {
        what, who, kindName: 'Profile change',
        facts: changes.flatMap(({ key, label, now, wanted }) => [
            [`Old ${label.toLowerCase()}`, text(key, request[now])], [`New ${label.toLowerCase()}`, text(key, request[wanted])],
        ]),
        effect: changes.some(({ key }) => key === 'email') ? `${who} logs in with the new email from then on.` : 'Used as soon as you approve it.',
        ...answers(`/profile-requests/${id}`, true, 'Approve change', () => (names ? `${who} has a new ${names}.` : 'The request is closed.'), `${what}, ${who}`),
    };
}

const ALERTS = {
    INACTIVITY_ON_HIGHWAY: ['Long stop on highway', 'It may have broken down.'],
    SUDDEN_DISCONNECTION: ['GPS signal lost', ''],
    SUSPICIOUS_DISTANCE: ['Impossible jump', 'The GPS device may be faulty, or someone changed its data.'],
    INACTIVE_VEHICLE: ['Inactive vehicle driving', 'Ask the owner whether it is in use again.'],
};

function alert(id, { type, vehicleNumber, description, occurrences, firstSeen }, owner) {
    const [what, advice] = ALERTS[type] ?? [typeName(type).replaceAll('_', ' '), ''];
    return {
        what, who: vehicleNumber ? plate(vehicleNumber) : 'Deleted vehicle', kindName: 'Alert', problem: true,
        facts: [['Owner', owner], occurrences > 1 && ['Happened', `${occurrences} times`], occurrences > 1 && ['First time', dayAndTime(firstSeen)]],
        effect: `${description} ${advice}`.trim(),
        yes: { label: 'Close alert', send: () => postRequest(`/admin/alerts/${id}/review`, {}), done: () => 'The alert is closed.' },
    };
}

function payment(id, { amount, month, dueDate, overdue, balance }, who) {
    const missing = amount - balance;
    return {
        what: `${rupees(amount)} not paid`, who, kindName: 'Failed payment', problem: true,
        facts: [['Bill', monthAndYear(month)], ['Wallet balance', rupees(balance)], missing > 0 && ['Missing', rupees(missing)],
            [overdue ? 'Overdue since' : 'Due', day(dueDate)]],
        effect: missing > 0 ? 'The wallet does not hold enough money.' : `The wallet holds enough money by now, but ${who} still has to pay the bill.`,
        yes: {
            label: 'Send reminder', send: () => postRequest(`/admin/bills/${id}/remind`, {}),
            done: () => `${who} was reminded. If the bill is not paid, it comes back here in a week.`,
        },
    };
}

const DESCRIBE = { RECHARGE: recharge, VEHICLE: vehicle, PROFILE: profile, ALERT: alert, PAYMENT: payment };

/** Everything the page shows about an entry of GET /admin/requests. Alerts and failed payments have no `no`. */
export function describe({ kind, id, since, userName, details }) {
    return { key: `${kind}-${id}`, kind, since: dayAndTime(since), ...DESCRIBE[kind](id, details, userName ?? 'Deleted user') };
}

const plain = (text) => text.toLowerCase().replace(/[\s-]/g, '');

/** Finds "tn45ab" in "TN45 AB 1234" */
export const matches = (request, text) => plain(`${request.what} ${request.who}`).includes(plain(text));
