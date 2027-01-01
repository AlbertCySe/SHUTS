import { useEffect, useRef, useState } from 'react';
import AdminPage, { Picked, WIDE } from '../layout/AdminPage';
import styles from '../layout/AdminDetails.module.css';
import FormEnd from '../layout/FormEnd';
import usePicked from '../layout/usePicked';
import useTask from '../layout/useTask';
import { byName, describe, matches, PRICE_MISTAKE, PRICES, readPoint, readPrices } from '../services/adminHighways';
import { deleteRequest, postRequest, putRequest } from '../services/api';
import { useAllHighways } from '../services/queries';
import Button from '../ui/Button';
import Dialog from '../ui/Dialog';
import Facts from '../ui/Facts';
import Failed from '../ui/Failed';
import Field from '../ui/Field';
import { monthName, thisMonth } from '../ui/format';
import PickTable from '../ui/PickTable';
import { RoadVehicles } from '../ui/RoadStrip';
import useMedia from '../ui/useMedia';
import useSettled from '../ui/useSettled';
import VehicleIcon from '../ui/VehicleIcon';
import own from './AdminHighways.module.css';

/** Room for the column with the status, and for the one with the distance */
const TABLET = '(min-width: 600px)';
const ROOMY = '(min-width: 1200px), (min-width: 800px) and (max-width: 1059.98px)';

/** The backend asks a route server for the road, in both directions. That can take longer than other requests. */
const SLOW = { timeout: 45_000 };

/** All highways: what is driven and earned there, prices, starting and stopping to charge, adding and deleting one */
export default function AdminHighways() {
    const highways = useAllHighways();
    const wide = useMedia(WIDE);
    const tablet = useMedia(TABLET);
    const roomy = useMedia(ROOMY);
    const [find, setFind] = useState('');
    const { task, done, problem, ended, busy, clear, start, close, send } = useTask();

    const all = (highways.data ?? []).map(describe).sort(byName);
    const list = all.filter((highway) => matches(highway, find));
    const [open, setPicked] = usePicked(list, wide);
    const adding = task?.type === 'add';

    const pick = (key) => { if (!busy) { clear(); setPicked(key); } };
    const add = (form) => send({
        type: 'add', key: 'add',
        send: () => postRequest('/highways', form, SLOW),
        said: ({ highwayName, roadUpdatedAt }) => `${highwayName} is added.${roadUpdatedAt ? '' : ' Its road was not found yet.'}`,
        then: ({ highwayId }) => { setFind(''); setPicked(String(highwayId)); },
        lost: 'The server did not answer. Check whether the highway is in the list before you try again.',
    });

    const shownKey = adding ? 'add' : open?.key;
    const problemHere = problem && problem.key === shownKey ? problem.text : '';
    const month = monthName(thisMonth());
    const columns = ['Highway', roomy && { name: `Driven in ${month}`, end: true }, { name: `Tolls in ${month}`, end: true }, tablet && 'Status'];
    const title = adding ? 'Add a highway' : open?.name;
    const details = adding ? <AddForm busy={busy} problem={problemHere} onCancel={close} onSend={add} /> : open && (
        <HighwayDetails key={open.key} highway={open} deleting={task?.type === 'delete' && task.key === open.key} ended={ended}
            busy={busy} done={wide ? '' : done} problem={problemHere} showFacts={!roomy}
            onSend={(wish) => send({ key: open.key, ...wish })} onClose={close}
            onDelete={() => start({ type: 'delete', key: open.key })} onDeleted={() => setPicked(null)} />
    );
    return (
        <AdminPage title={highways.data ? `${all.length} ${all.length === 1 ? 'highway' : 'highways'}` : 'Highways'} done={done}
            problem={problem && !problemHere ? problem.text : ''}
            search={{ label: 'Name of a highway', value: find, onChange: (text) => { clear(); setFind(text); } }}
            action={<Button disabled={busy} onClick={() => start({ type: 'add' })}>Add highway</Button>}>
            <div>
                <Failed queries={[highways]} />
                {highways.isPending && <p className={styles.none}>Loading the highways…</p>}
                {list.length > 0 && (
                    <PickTable columns={columns.filter(Boolean)} picked={adding ? null : open?.key} onPick={pick}
                        rows={list.map(({ key, name, length, km, tolls, state, charging, problem: wrong }) => ({
                            key, title: name, note: tablet ? length : state, problem: !tablet && wrong,
                            cells: [
                                roomy && km, tolls,
                                tablet && <span className={wrong ? styles.red : charging ? styles.green : styles.soft}>{state}</span>,
                            ].filter(Boolean),
                        }))} />
                )}
                {highways.data && list.length === 0 && <p className={styles.none}>{all.length ? 'No highway matches.' : 'There are no highways yet.'}</p>}
            </div>
            {details && (wide
                ? <Picked label={adding ? 'Add a highway' : 'Selected highway'}><h2 className={styles.title}>{title}</h2>{details}</Picked>
                : (
                    <Dialog key={shownKey} title={title} focusTitle={!adding}
                        onClose={() => { if (!busy) { if (task) close(); else pick(null); } }}>{details}</Dialog>
                ))}
        </AdminPage>
    );
}

function HighwayDetails({ highway, deleting, ended, busy, done, problem, showFacts, onSend, onClose, onDelete, onDeleted }) {
    const { highwayId, name, charging, roadKnown, lengthKm, length, state, now, vehicles, facts, prices, canDelete } = highway;
    const [wrong, setWrong] = useState('');
    const line = useRef(null);
    const justChanged = ended === 'charging';

    // The button that had the focus is gone
    useEffect(() => { if (justChanged) line.current.focus(); }, [charging, justChanged]);

    const save = (event) => {
        event.preventDefault();
        const typed = readPrices(new FormData(event.target));
        const same = typed && PRICES.every(([, , field]) => typed[field] === prices[field]);
        const mistake = !typed ? PRICE_MISTAKE : same ? 'You have not changed any price yet.' : '';
        setWrong(mistake);
        if (!mistake && !busy) {
            onSend({ type: 'prices', send: () => putRequest(`/highways/${highwayId}/prices`, typed), said: () => `New prices saved for ${name}.` });
        }
    };
    const charge = () => {
        setWrong('');
        onSend({
            type: 'charging', send: () => postRequest(`/admin/highways/${highwayId}/${charging ? 'stop' : 'start'}`, {}),
            said: () => (charging ? `${name} no longer charges tolls.` : `${name} charges tolls from now on.`),
        });
    };
    const findRoad = () => onSend({
        type: 'road', send: () => postRequest(`/highways/${highwayId}/road`, {}, SLOW), said: ({ message }) => `${name}: ${message}`,
    });
    return (
        <div className={styles.details}>
            <p ref={line} tabIndex={-1} className={`${styles.status} ${styles.strong} ${charging ? styles.green : styles.soft}`}>{charging ? 'Charging' : state}</p>
            {done && <p role="status" className={styles.done}>{done}</p>}
            <div className={own.road}>
                <RoadVehicles vehicles={vehicles} roadKm={lengthKm} label={`${length}. ${now}`} />
                <div className={own.below}>
                    <p>{now}</p>
                    <button type="button" className={own.find} disabled={busy} onClick={findRoad}>{roadKnown ? 'Find road again' : 'Find road'}</button>
                </div>
                {!roadKnown && (
                    <p className={styles.problem}>The real road is not known. Only vehicles on the straight line between both ends can be charged.</p>
                )}
            </div>
            {showFacts && <Facts facts={facts} />}
            <form onSubmit={save} onChange={() => setWrong('')} className={styles.form}>
                <PriceFields key={Object.values(prices).join()} prices={prices} />
                <p className={styles.text}>
                    {charging ? 'New prices count for trips that start after you save.' : 'Nobody is charged on it until you press Start charging.'}
                </p>
                {(wrong || problem) && <p role="alert" className={styles.problem}>{wrong || problem}</p>}
                {!deleting && (
                    <div className={styles.buttons}>
                        <Button type="submit" disabled={busy}>Save prices</Button>
                        <ChargeButton key={String(charging)} charging={charging} busy={busy} onPress={charge} />
                        {canDelete && <Button kind="danger" autoFocus={ended === 'delete'} disabled={busy} onClick={onDelete}>Delete</Button>}
                    </div>
                )}
            </form>
            {deleting && (
                <div className={`${styles.form} ${styles.part}`}>
                    <p className={styles.text}>Delete {name}? This cannot be undone.</p>
                    <div className={styles.actions}>
                        <Button kind="danger" disabled={busy} onClick={() => onSend({
                            type: 'delete', send: () => deleteRequest(`/highways/${highwayId}`), said: () => `${name} is deleted.`, then: onDeleted,
                        })}>Delete highway</Button>
                        <Button kind="quiet" autoFocus disabled={busy} onClick={onClose}>Keep it</Button>
                    </div>
                </div>
            )}
        </div>
    );
}

/** A new button after each change, so the second half of a double click does not undo it */
function ChargeButton({ charging, busy, onPress }) {
    const settled = useSettled();
    return (
        <Button kind={charging ? 'danger' : 'quiet'} disabled={busy} onClick={() => { if (settled()) onPress(); }}>
            {charging ? 'Stop charging' : 'Start charging'}
        </Button>
    );
}

function PriceFields({ prices = {} }) {
    return (
        <fieldset className={own.group}>
            <legend>Price per km, in ₹</legend>
            <div className={own.pair}>
                {PRICES.map(([type, label, field]) => (
                    <Field key={field} name={field} defaultValue={prices[field]} required inputMode="decimal" autoComplete="off" maxLength={8}
                        label={<span className={own.type}><span aria-hidden="true"><VehicleIcon type={type} ground="var(--panel)" /></span>{label}</span>} />
                ))}
            </div>
        </fieldset>
    );
}

/** `onSend` gets what the backend needs */
function AddForm({ busy, problem, onCancel, onSend }) {
    const [wrong, setWrong] = useState('');
    const submit = (event) => {
        event.preventDefault();
        const form = new FormData(event.target);
        const [from, to, prices] = [readPoint(form.get('start')), readPoint(form.get('end')), readPrices(form)];
        const mistake = !from || !to ? 'Enter both points as two numbers with a comma, like 10.7905, 78.7047.' : !prices ? PRICE_MISTAKE : '';
        setWrong(mistake);
        if (mistake || busy) return;
        onSend({
            highwayName: form.get('name').trim(), ...prices,
            startLatitude: from[0], startLongitude: from[1], endLatitude: to[0], endLongitude: to[1],
        });
    };
    return (
        <form onSubmit={submit} onChange={() => setWrong('')} className={styles.form}>
            <Field label="Name" name="name" placeholder="Trichy-Madurai Highway" required maxLength={100} autoComplete="off" autoFocus />
            <div className={own.group}>
                <div className={own.pair}>
                    <Field label="Start point" name="start" placeholder="10.7905, 78.7047" required autoComplete="off" />
                    <Field label="End point" name="end" placeholder="9.9252, 78.1198" required autoComplete="off" />
                </div>
                <p className={own.hint}>Right-click a place in Google Maps to copy its point. SHUTS finds the road between them.</p>
            </div>
            <PriceFields />
            <p className={styles.text}>Nobody is charged on it until you press Start charging.</p>
            <FormEnd busy={busy} problem={wrong || problem} label={busy ? 'Finding the road…' : 'Add highway'} onCancel={onCancel} />
        </form>
    );
}
