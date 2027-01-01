import { finds, km, monthName, rupees, thisMonth } from '../ui/format';
import { TYPES } from './vehicles';

/** The price of each vehicle type: [type, name, field in the data] */
export const PRICES = [
    ['BIKE', TYPES.BIKE, 'ratePerKmForBike'],
    ['CAR', TYPES.CAR, 'ratePerKmForCar'],
    ['TRUCK', TYPES.TRUCK, 'ratePerKmForTruck'],
    ['BUS', TYPES.BUS, 'ratePerKmForBus'],
];

const onItNow = (count) => (count === 0 ? 'No vehicle on it now' : `${count} ${count === 1 ? 'vehicle' : 'vehicles'} on it now`);

/** Everything the page shows about an entry of GET /admin/highways */
export function describe(highway) {
    const { highwayId, highwayName: name, lengthKm, roadKnown, charging, kmThisMonth, tollsThisMonth, used, vehicles } = highway;
    return {
        key: String(highwayId), highwayId, name, charging, roadKnown, lengthKm, vehicles,
        length: roadKnown ? `${Math.round(lengthKm)}\u00a0km long` : 'Road not found',
        state: !charging ? 'Not charging' : roadKnown ? 'Charging' : 'Road not found',
        problem: charging && !roadKnown,
        km: km(kmThisMonth), tolls: rupees(tollsThisMonth),
        facts: [[`Driven in ${monthName(thisMonth())}`, km(kmThisMonth)], [`Tolls in ${monthName(thisMonth())}`, rupees(tollsThisMonth)]],
        now: charging ? onItNow(vehicles.length) : 'Vehicles are not counted while it does not charge.',
        prices: Object.fromEntries(PRICES.map(([, , field]) => [field, highway[field].toFixed(2)])),
        canDelete: !charging && !used,
    };
}

export const byName = (a, b) => a.name.localeCompare(b.name);
export const matches = ({ name }, text) => finds(name, text);

/** Typed prices as { ratePerKmForCar: '2.50', … }, or null if one is not a price */
export function readPrices(form) {
    const prices = PRICES.map(([, , field]) => [field, String(form.get(field)).replace(/[₹\s]/g, '').replace(',', '.')]);
    return prices.every(([, price]) => /^\d{1,4}(\.\d{1,2})?$/.test(price) && Number(price) > 0)
        ? Object.fromEntries(prices.map(([field, price]) => [field, Number(price).toFixed(2)])) : null;
}

export const PRICE_MISTAKE = 'Enter every price as a number above 0, like 2.50.';

/** "10.7905, 78.7047" → [10.7905, 78.7047], or null */
export function readPoint(text) {
    const numbers = text.replace(/[()\s]/g, '').match(/^(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)$/);
    return numbers && [Number(numbers[1]), Number(numbers[2])];
}
