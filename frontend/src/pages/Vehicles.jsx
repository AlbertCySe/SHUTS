import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useSearchParams } from 'react-router-dom';
import { postRequest, problemOf } from '../services/api';
import { getSession } from '../services/auth';
import { useLatestTrips, useTripsOfMonth, useVehicleRequests, useVehicles } from '../services/queries';
import Button from '../ui/Button';
import Dialog, { DialogButtons } from '../ui/Dialog';
import Failed from '../ui/Failed';
import Field from '../ui/Field';
import { km, monthName, onDay, plateText, since, thisMonth } from '../ui/format';
import Plate from '../ui/Plate';
import RoadStrip from '../ui/RoadStrip';
import styles from './Vehicles.module.css';

const TYPES = { CAR: 'Car', BIKE: 'Bike', TRUCK: 'Truck', BUS: 'Bus' };
const ORDER = { ACTIVE: 0, INACTIVE: 1, SCRAPPED: 2 };

/** What was asked for, while it waits */
const ASKED = {
    SELL: 'Sale requested',
    MODIFY: 'New number requested',
    DEACTIVATE: 'Pause requested',
    ACTIVATE: 'You asked to use it again',
    SCRAP: 'Scrapping requested',
};

/** The vehicles of the user. Every change is a request that an admin approves. With ?add the form for a new one is open. */
export default function Vehicles() {
    const userId = getSession()?.userId;
    const queryClient = useQueryClient();
    const [address, setAddress] = useSearchParams();
    const vehicles = useVehicles(userId);
    const requests = useVehicleRequests(userId);
    const latest = useLatestTrips(userId);
    const month = useTripsOfMonth(userId, thisMonth());
    const [openId, setOpenId] = useState(null);
    const [asking, setAsking] = useState(null); // { type, vehicle } while the form for a change is open

    const request = useMutation({
        mutationFn: (wish) => postRequest('/vehicle-requests', { userId: String(userId), ...wish }),
        // Also after a failure: the request may have arrived although the answer got lost
        onSettled: () => queryClient.invalidateQueries({ queryKey: ['user', userId] }),
    });

    const adding = address.has('add');
    const waiting = requests.data?.filter((wish) => wish.status === 'PENDING') ?? [];
    const added = waiting.filter((wish) => wish.requestType === 'ADD');
    const sorted = vehicles.data && [...vehicles.data].sort((a, b) => ORDER[a.status] - ORDER[b.status] || a.vehicleId - b.vehicleId);
    const problem = request.isError ? problemOf(request.error) : null;

    const close = () => {
        if (request.isPending) return;
        request.reset();
        setAsking(null);
        if (adding) setAddress({}, { replace: true });
    };

    const send = (wish) => request.mutate(wish, {
        onSuccess: () => {
            setAsking(null);
            setOpenId(null);
            setAddress({}, { replace: true });
        },
    });

    const change = (type, vehicle) => {
        request.reset();
        if (type === 'DEACTIVATE' || type === 'ACTIVATE') send({ requestType: type, vehicleId: String(vehicle.vehicleId) });
        else setAsking({ type, vehicle });
    };

    const toggle = (vehicle) => {
        if (request.isPending) return;
        request.reset();
        setOpenId(openId === vehicle.vehicleId ? null : vehicle.vehicleId);
    };

    const form = { busy: request.isPending, problem, onClose: close, onSend: send };
    return (
        <div className={styles.page}>
            <Failed queries={[vehicles, requests, latest, month]} />
            {added.some((wish) => wish.id === request.data?.id) && (
                <p role="status" className={`${styles.notice} ${styles.sent}`}>Request sent. You get a notification when it is approved.</p>
            )}
            {vehicles.isPending && <p className={styles.none}>Loading your vehicles…</p>}
            {sorted?.length === 0 && requests.data && added.length === 0 && (
                <p className={styles.none}>No vehicles yet. Add yours, and after an admin approves it, its trips on tolled highways are recorded.</p>
            )}
            <div className={styles.vehicles}>
                {sorted?.map((vehicle) => (
                    <Vehicle key={vehicle.vehicleId} vehicle={vehicle} latest={latest.data} month={month.data}
                        asked={waiting.find((wish) => wish.vehicleId === vehicle.vehicleId)} ready={Boolean(requests.data)}
                        open={openId === vehicle.vehicleId} busy={request.isPending} problem={asking || adding ? null : problem}
                        onToggle={() => toggle(vehicle)} onChange={(type) => change(type, vehicle)} />
                ))}
                {added.map((wish) => (
                    <article key={wish.id} className={`${styles.vehicle} ${styles.waiting}`}>
                        <Plate number={wish.requestedVehicleNumber} />
                        <div>
                            <h2>Waiting for approval</h2>
                            <p className={styles.soft}>{TYPES[wish.requestedVehicleType]}, requested {onDay(wish.createdAt)}</p>
                        </div>
                    </article>
                ))}
            </div>
            {adding && <AddForm {...form} />}
            {asking?.type === 'SELL' && <SellForm vehicle={asking.vehicle} {...form} />}
            {asking?.type === 'MODIFY' && <NumberForm vehicle={asking.vehicle} {...form} />}
            {asking?.type === 'SCRAP' && <ScrapForm vehicle={asking.vehicle} {...form} />}
        </div>
    );
}

function Vehicle({ vehicle, latest, month, asked, ready, open, busy, problem, onToggle, onChange }) {
    const { vehicleNumber, vehicleType, status } = vehicle;
    const isOfVehicle = (trip) => trip.vehicleNumber === vehicleNumber;
    const trip = latest?.find((other) => isOfVehicle(other) && !other.leftAt);
    const scrapped = status === 'SCRAPPED';
    const paused = status === 'INACTIVE';
    const state = scrapped ? 'Scrapped' : paused ? 'Paused' : trip ? 'Driving now' : 'Parked';
    const actions = [['SELL', 'Sell'], ['MODIFY', 'Edit'], paused ? ['ACTIVATE', 'Use again'] : ['DEACTIVATE', 'Pause'], ['SCRAP', 'Scrap']];
    return (
        <article className={`${styles.vehicle} ${scrapped ? styles.scrapped : ''}`}>
            <Plate number={vehicleNumber} />
            {trip && !scrapped && (
                <div className={styles.road}>
                    <RoadStrip trip={trip} />
                    <p className={styles.soft}>{trip.highwayName}, {since(trip.enteredAt)}</p>
                </div>
            )}
            <div className={styles.row}>
                <div>
                    <h2 className={state === 'Driving now' ? styles.driving : undefined}>{state}</h2>
                    <p className={styles.soft}>{TYPES[vehicleType]}{latest && month && `, ${drivenNote(latest, month.filter(isOfVehicle), isOfVehicle)}`}</p>
                </div>
                {ready && !asked && !scrapped && (
                    <Button kind="quiet" aria-expanded={open} aria-label={`${open ? 'Close' : 'Change'} ${plateText(vehicleNumber)}`} onClick={onToggle}>
                        {open ? 'Close' : 'Change'}
                    </Button>
                )}
            </div>
            {open && !asked && !scrapped && (
                <div className={styles.change}>
                    <div className={styles.actions}>
                        {actions.map(([type, label]) => (
                            <button key={type} type="button" disabled={busy} onClick={() => onChange(type)}>{label}</button>
                        ))}
                    </div>
                    {problem ? <p role="alert" className={styles.problem}>{problem}</p>
                        : <p className={styles.soft}>An admin checks every change first.</p>}
                </div>
            )}
            {asked && <p role="status" className={styles.notice}>{ASKED[asked.requestType]}, waiting for approval</p>}
        </article>
    );
}

/** `latest` holds the last ten trips of all vehicles, so an older trip may be missing from it */
function drivenNote(latest, ofMonth, isOfVehicle) {
    const name = monthName(thisMonth());
    if (ofMonth.length > 0) return `${km(ofMonth.reduce((sum, trip) => sum + trip.distanceKm, 0))} in ${name}`;
    const last = latest.find(isOfVehicle);
    if (last && !last.leftAt) return `${km(last.distanceKm)} so far`; // set off at the end of last month
    if (last) return `last trip ${onDay(last.enteredAt)}`;
    return latest.length < 10 ? 'no trips yet' : `no trips in ${name}`;
}

/** Form in a dialog. `onSubmit` gets what was typed. */
function RequestForm({ title, busy, problem, onClose, onSubmit, children }) {
    const submit = (event) => {
        event.preventDefault();
        if (!busy) onSubmit(Object.fromEntries(new FormData(event.target)));
    };
    return (
        <Dialog title={title} onClose={onClose}>
            <form onSubmit={submit} className={styles.form}>
                {children}
                {problem && <p role="alert" className={styles.problem}>{problem}</p>}
                <DialogButtons>
                    <Button kind="quiet" disabled={busy} onClick={onClose}>Cancel</Button>
                    <Button type="submit" disabled={busy}>{busy ? 'Sending…' : 'Send request'}</Button>
                </DialogButtons>
            </form>
        </Dialog>
    );
}

/** Spaces do not matter, the backend removes them */
function NumberField(props) {
    return (
        <Field label="Vehicle number" name="number" required maxLength={20} autoComplete="off" autoCapitalize="characters"
            spellCheck={false} className={styles.number} {...props} />
    );
}

function AddForm({ onSend, ...form }) {
    const [type, setType] = useState('CAR');
    return (
        <RequestForm title="Add a vehicle" {...form}
            onSubmit={({ number }) => onSend({ requestType: 'ADD', requestedVehicleNumber: number, requestedVehicleType: type })}>
            <NumberField placeholder="TN45 AB 1234" />
            <div role="group" aria-label="Type" className={styles.types}>
                {Object.entries(TYPES).map(([value, label]) => (
                    <button key={value} type="button" aria-pressed={value === type} onClick={() => setType(value)}>{label}</button>
                ))}
            </div>
        </RequestForm>
    );
}

function SellForm({ vehicle, onSend, ...form }) {
    return (
        <RequestForm title={`Sell ${plateText(vehicle.vehicleNumber)}`} {...form}
            onSubmit={({ email }) => onSend({ requestType: 'SELL', vehicleId: String(vehicle.vehicleId), newOwnerEmail: email })}>
            <Field label="Email of the new owner" name="email" type="email" required autoComplete="off" className={styles.email} />
            <p className={styles.explain}>The new owner needs a SHUTS account. Trips until the sale stay on your bill.</p>
        </RequestForm>
    );
}

function NumberForm({ vehicle, onSend, ...form }) {
    return (
        <RequestForm title="Correct the number" {...form}
            onSubmit={({ number }) => onSend({ requestType: 'MODIFY', vehicleId: String(vehicle.vehicleId), requestedVehicleNumber: number })}>
            <NumberField defaultValue={plateText(vehicle.vehicleNumber)} />
        </RequestForm>
    );
}

function ScrapForm({ vehicle, onSend, ...form }) {
    return (
        <RequestForm title={`Scrap ${plateText(vehicle.vehicleNumber)}?`} {...form}
            onSubmit={() => onSend({ requestType: 'SCRAP', vehicleId: String(vehicle.vehicleId) })}>
            <p className={styles.explain}>A scrapped vehicle cannot be used, sold or changed again. To stop using it for a while, pause it instead.</p>
        </RequestForm>
    );
}
