import { useEffect, useId, useRef, useState } from 'react';
import { useLocation } from 'react-router-dom';
import AdminPage, { Picked, WIDE } from '../layout/AdminPage';
import styles from '../layout/AdminDetails.module.css';
import FormEnd from '../layout/FormEnd';
import usePicked from '../layout/usePicked';
import useTask from '../layout/useTask';
import { describe, findUsers, inOrder, KINDS } from '../services/adminVehicles';
import { postRequest } from '../services/api';
import { useAllVehicles, useUsers } from '../services/queries';
import Button from '../ui/Button';
import Dialog from '../ui/Dialog';
import Facts from '../ui/Facts';
import Failed from '../ui/Failed';
import Field from '../ui/Field';
import Filters from '../ui/Filters';
import { finds, monthName, plateLine, thisMonth } from '../ui/format';
import PickTable from '../ui/PickTable';
import Plate from '../ui/Plate';
import { RoadPlace } from '../ui/RoadStrip';
import useMedia from '../ui/useMedia';
import useSettled from '../ui/useSettled';
import { NumberField, TypeButtons } from '../ui/VehicleFields';

/** Room for the column with the status, and for the one with the distance */
const TABLET = '(min-width: 600px)';
const ROOMY = '(min-width: 1200px), (min-width: 800px) and (max-width: 1059.98px)';
const COLOURS = { DRIVING: styles.green, GPS: styles.red, WAITING: styles.amber };

/** All vehicles with what they are doing, pausing one, and adding one for a user */
export default function AdminVehicles() {
    const vehicles = useAllVehicles();
    const wide = useMedia(WIDE);
    const tablet = useMedia(TABLET);
    const roomy = useMedia(ROOMY);
    const [kind, setKind] = useState('');
    const [find, setFind] = useState('');
    const { task, done, problem, ended, busy, clear, start, close, send } = useTask();

    const all = (vehicles.data ?? []).map(describe).sort(inOrder);
    const matching = (ofKind, text) => all.filter((vehicle) => (!ofKind || vehicle.kind === ofKind) && finds(vehicle.text, text));
    const list = matching(kind, find);
    // A vehicle that drives off leaves the list "Parked", but what the admin reads must not turn into another one
    const [open, setPicked] = usePicked(list, wide, all, useLocation().state?.open);
    const adding = task?.type === 'add';

    const pick = (key) => { if (!busy) { clear(); setPicked(key); } };
    const narrow = (ofKind, text) => {
        clear();
        setKind(ofKind);
        setFind(text);
        if (!matching(ofKind, text).includes(open)) setPicked(null);
    };
    const show = (key) => { setKind(''); setFind(''); setPicked(key); };
    const add = ({ number, type, owner }) => send({
        type: 'add', key: 'add',
        send: () => postRequest(`/users/${owner.userId}/vehicles`, { vehicleNumber: number, vehicleType: type }),
        said: (vehicle) => `${plateLine(vehicle.vehicleNumber)} is added for ${owner.name}.`,
        then: (vehicle) => show(String(vehicle.vehicleId)),
    });
    const change = ({ key, vehicleId, number }, way) => send({
        type: 'change', key,
        send: () => postRequest(`/admin/vehicles/${vehicleId}/${way}`, {}),
        said: () => `${number} is ${way === 'pause' ? 'paused' : 'in use again'}.`,
        then: () => show(key), // in a filtered list, the vehicle would disappear
    });

    const shownKey = adding ? 'add' : open?.key;
    const problemHere = problem && problem.key === shownKey ? problem.text : '';
    const columns = ['Vehicle', 'Owner', roomy && { name: monthName(thisMonth()), end: true }, tablet && 'Status'];
    const details = adding ? <AddForm busy={busy} problem={problemHere} onCancel={close} onSend={add} /> : open && (
        <VehicleDetails key={`${open.key} ${open.canResume}`} vehicle={open} changed={ended === 'change'} busy={busy} done={wide ? '' : done}
            problem={problemHere} onChange={(way) => change(open, way)} />
    );
    return (
        <AdminPage title={vehicles.data ? `${all.length} ${all.length === 1 ? 'vehicle' : 'vehicles'}` : 'Vehicles'} done={done}
            problem={problem && !problemHere ? problem.text : ''}
            search={{ label: 'Vehicle number or owner', value: find, onChange: (text) => narrow(kind, text) }}
            action={<Button disabled={busy} onClick={() => start({ type: 'add' })}>Add vehicle</Button>}
            filters={(
                <Filters label="Status" value={kind} onChange={(value) => narrow(value, find)}
                    options={[{ value: '', label: 'All' }, ...KINDS].map((other) => ({
                        ...other, count: vehicles.data && all.filter((vehicle) => !other.value || vehicle.kind === other.value).length,
                    }))} />
            )}>
            <div>
                <Failed queries={[vehicles]} />
                {vehicles.isPending && <p className={styles.none}>Loading the vehicles…</p>}
                {list.length > 0 && (
                    <PickTable key={kind} columns={columns.filter(Boolean)} picked={adding ? null : open?.key} onPick={pick}
                        rows={list.map(({ key, number, type, owner, km, state, kind: itsKind }) => ({
                            key, title: number, note: tablet ? type : state, problem: !tablet && itsKind === 'GPS',
                            cells: [owner, roomy && km, tablet && <span className={COLOURS[itsKind] ?? styles.soft}>{state}</span>].filter((cell) => cell !== false),
                        }))} />
                )}
                {vehicles.data && list.length === 0 && <p className={styles.none}>{all.length ? 'No vehicle matches.' : 'There are no vehicles yet.'}</p>}
            </div>
            {details && (wide
                ? (
                    <Picked label={adding ? 'Add a vehicle' : 'Selected vehicle'}>
                        <h2 className={adding ? styles.title : styles.plate}>{adding ? 'Add a vehicle' : <Plate number={open.plate} />}</h2>
                        {details}
                    </Picked>
                ) : (
                    <Dialog key={shownKey} title={adding ? 'Add a vehicle' : open.number} focusTitle={!adding}
                        onClose={() => { if (!busy) { if (adding) close(); else pick(null); } }}>{details}</Dialog>
                ))}
        </AdminPage>
    );
}

function VehicleDetails({ vehicle, changed, busy, done, problem, onChange }) {
    const { vehicleId, vehicleType, kind, state, effect, place, facts, requestKey, canPause, canResume } = vehicle;
    const settled = useSettled();
    const line = useRef(null);
    const justChanged = useRef(changed);

    // The button that had the focus is gone
    useEffect(() => { if (justChanged.current) line.current?.focus(); }, []);

    const press = (way) => ({ disabled: busy, onClick: () => { if (settled()) onChange(way); } });
    return (
        <div className={styles.details}>
            <p ref={line} tabIndex={-1} className={`${styles.status} ${styles.strong} ${COLOURS[kind] ?? styles.soft}`}>{state}</p>
            {done && <p role="status" className={styles.done}>{done}</p>}
            {place && (
                <div>
                    <RoadPlace type={vehicleType} km={place.km} roadKm={place.roadKm} />
                    <p className={styles.caption}>{place.text}</p>
                </div>
            )}
            <Facts facts={facts} />
            <p className={styles.text}>{effect}</p>
            {problem && <p role="alert" className={styles.problem}>{problem}</p>}
            <div className={styles.actions}>
                {canResume && <Button {...press('resume')}>Resume vehicle</Button>}
                {requestKey && <Button kind="quiet" to="/admin" state={{ open: requestKey }}>{requestKey.startsWith('ALERT') ? 'Open alert' : 'Open request'}</Button>}
                {vehicleId && <Button kind="quiet" to={`/admin/vehicles/${vehicleId}`}>Map and trips</Button>}
                {canPause && <Button kind="danger" {...press('pause')}>Pause vehicle</Button>}
            </div>
        </div>
    );
}

/** `onSend` gets { number, type, owner }, where owner is one of the users */
function AddForm({ busy, problem, onCancel, onSend }) {
    const users = useUsers();
    const choices = useId();
    const [type, setType] = useState('CAR');
    const [typed, setTyped] = useState('');
    const [wrong, setWrong] = useState('');
    const found = findUsers(users.data ?? [], typed);

    const submit = (event) => {
        event.preventDefault();
        const mistake = !users.data ? 'The users are still loading. Please try again in a moment.'
            : found.length === 0 ? 'No user has this name or email.'
                : found.length > 1 ? `${found.length} users match. Enter the email of the owner.` : '';
        setWrong(mistake);
        if (!mistake && !busy) onSend({ number: new FormData(event.target).get('number'), type, owner: found[0] });
    };
    return (
        <form onSubmit={submit} className={styles.form}>
            <Failed queries={[users]} />
            <NumberField placeholder="TN45 AB 1234" autoFocus />
            <TypeButtons value={type} onChange={setType} />
            <Field label="Owner" type="search" list={choices} required autoComplete="off" value={typed}
                onChange={(e) => { setTyped(e.target.value); setWrong(''); }}
                hint={found.length === 1 ? `${found[0].name}, ${found[0].email}` : 'Name or email of a user'} />
            <datalist id={choices}>
                {users.data?.map(({ userId, name, email }) => <option key={userId} value={email}>{name}</option>)}
            </datalist>
            <p className={styles.text}>The owner gets a notification. Tolls of this vehicle will be on their bill.</p>
            <FormEnd busy={busy} problem={wrong || problem} label="Add vehicle" onCancel={onCancel} />
        </form>
    );
}
