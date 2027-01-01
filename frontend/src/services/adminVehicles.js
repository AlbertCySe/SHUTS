import { dayAndTime, finds, km, monthName, onDay, plateLine, plateText, thisMonth } from '../ui/format';
import { alertWords } from './requests';
import { ASKED, TYPES } from './vehicles';

/** The filters. A scrapped vehicle is only in the whole list. */
export const KINDS = [
    { value: 'DRIVING', label: 'Driving now' },
    { value: 'PARKED', label: 'Parked' },
    { value: 'GPS', label: 'GPS problems' },
    { value: 'WAITING', label: 'Waiting' },
    { value: 'PAUSED', label: 'Paused' },
];

const WAITING = { ...ASKED, ADD: 'New, not approved', ACTIVATE: 'Wants to use it again' };

/** What the owner asked for, as a sentence */
function wish({ type, since, newOwner }, owner) {
    if (type === 'ADD') return `${owner} asked to add this vehicle ${onDay(since)}.`;
    if (type === 'SELL') return `The sale to ${newOwner ?? 'someone without an account'} is waiting for your approval.`;
    return `${owner} asked for this ${onDay(since)}. It is waiting for your approval.`;
}

/** What matters most about the vehicle: [kind, status, explanation, key of the request it is about] */
function stateOf({ status, driving, lastSeen, alerts, request }, owner) {
    const inUse = status === 'ACTIVE';
    // Alerts from before a pause, or from before it ended, no longer say anything about the vehicle
    const alert = alerts.find(({ type }) => (type === 'INACTIVE_VEHICLE') === !inUse);
    if (request) return ['WAITING', WAITING[request.type], wish(request, owner), `VEHICLE-${request.id}`];
    if (alert) {
        const [what, advice] = alertWords(alert.type);
        return ['GPS', what, `${alert.description} ${advice}`.trim(), `ALERT-${alert.id}`];
    }
    if (status === 'SCRAPPED') return ['', 'Scrapped', 'A scrapped vehicle cannot be used again.'];
    if (!inUse) return ['PAUSED', 'Paused', 'This vehicle is paused, so its trips are not charged. Resume it when it is back on the road.'];
    const pause = 'You can pause this vehicle if it is off the road.';
    if (!lastSeen) return ['PARKED', 'Parked', `No GPS data has arrived from this vehicle yet. ${pause}`];
    return driving ? ['DRIVING', 'Driving now', `Everything works. ${pause}`] : ['PARKED', 'Parked', `Everything works. ${pause}`];
}

const seen = (time) => (Date.now() - new Date(time) < 60_000 ? 'Now' : dayAndTime(time));

/** Everything the page shows about an entry of GET /admin/vehicles. A new vehicle that waits has no `vehicleId`. */
export function describe(vehicle) {
    const { vehicleId, vehicleNumber, vehicleType, status, ownerEmail, driving, lastSeen, kmThisMonth, place, request } = vehicle;
    const owner = vehicle.ownerName ?? 'Deleted user';
    const [kind, state, effect, requestKey] = stateOf(vehicle, owner);
    const type = TYPES[vehicleType] ?? 'Unknown type';
    return {
        key: vehicleId ? String(vehicleId) : `request-${request.id}`,
        vehicleId, number: plateLine(vehicleNumber), plate: vehicleNumber, owner, type, vehicleType, kind, state, effect, requestKey,
        scrapped: status === 'SCRAPPED',
        canPause: status === 'ACTIVE' && !request,
        canResume: status === 'INACTIVE' && !request,
        km: vehicleId ? km(kmThisMonth) : '',
        place: place && { ...place, text: `${driving ? '' : 'Last on '}${place.highwayName}, km ${Math.round(place.km)}` },
        text: `${plateText(vehicleNumber)} ${owner} ${ownerEmail ?? ''}`,
        facts: [
            ['Owner', owner], ['Type', type], vehicleId && ['Last seen', lastSeen ? seen(lastSeen) : 'Never'],
            vehicleId && [`Driven in ${monthName(thisMonth())}`, km(kmThisMonth)],
        ],
    };
}

/** By number, scrapped ones at the end */
export const inOrder = (a, b) => a.scrapped - b.scrapped || a.plate.localeCompare(b.plate);

/** The users that a typed name or email can mean. Somebody with exactly this name or email comes before similar ones. */
export function findUsers(users, typed) {
    const text = typed.trim().toLowerCase();
    if (!text) return [];
    const exact = users.filter(({ name, email }) => [name, email].some((value) => value.toLowerCase() === text));
    return exact.length ? exact : users.filter(({ name, email }) => finds(`${name} ${email}`, text));
}
