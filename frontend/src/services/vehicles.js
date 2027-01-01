export const TYPES = { CAR: 'Car', BIKE: 'Bike', TRUCK: 'Truck', BUS: 'Bus' };

/** What the owner asked for, while it waits */
export const ASKED = {
    SELL: 'Sale requested',
    MODIFY: 'New number requested',
    DEACTIVATE: 'Pause requested',
    ACTIVATE: 'You asked to use it again',
    SCRAP: 'Scrapping requested',
};

const ORDER = { ACTIVE: 0, INACTIVE: 1, SCRAPPED: 2 };

/** For sorting: vehicles in use first, then paused and scrapped ones */
export const byStatus = (a, b) => ORDER[a.status] - ORDER[b.status] || a.vehicleId - b.vehicleId;
