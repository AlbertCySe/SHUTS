import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import AdminPage, { Picked, WIDE } from '../layout/AdminPage';
import styles from '../layout/AdminDetails.module.css';
import FormEnd from '../layout/FormEnd';
import usePicked from '../layout/usePicked';
import useTask from '../layout/useTask';
import { billCount, created, describe, filtersFor, isMonth, matches, preview, totalsOf } from '../services/adminBills';
import { postRequest } from '../services/api';
import { isUnknown, useBillsOfMonth, useBillsOfUser, useUnbilled } from '../services/queries';
import Button from '../ui/Button';
import Dialog from '../ui/Dialog';
import Facts from '../ui/Facts';
import Failed from '../ui/Failed';
import Filters from '../ui/Filters';
import { monthAndYear, monthName } from '../ui/format';
import MonthSwitch from '../ui/MonthSwitch';
import PickTable from '../ui/PickTable';
import useMedia from '../ui/useMedia';
import useSettled from '../ui/useSettled';
import own from './AdminBilling.module.css';

/** Room for the column with the status, and for the one with the wallet */
const TABLET = '(min-width: 600px)';
const ROOMY = '(min-width: 1200px), (min-width: 800px) and (max-width: 1059.98px)';
const COLOURS = { PAID: styles.green, DUPLICATE: styles.amber };

const colourOf = ({ problem, kind }) => (problem ? styles.red : COLOURS[kind] ?? styles.soft);

/** Billing may send an email for each bill */
const SLOW = { timeout: 120_000 };

/** The bills of a month (?month=2026-12), or all bills of one user (?user=2) */
export default function AdminBilling() {
    const [params, setParams] = useSearchParams();
    const user = params.get('user');
    const month = isMonth(params.get('month')) ? params.get('month') : undefined;
    return user
        ? <OfUser key={user} userId={user} />
        : <OfMonth wanted={month} onMonth={(other) => setParams({ month: other }, { replace: true })} />;
}

function OfUser({ userId }) {
    const query = useBillsOfUser(userId);
    const unknown = isUnknown(query.error);
    return (
        <Bills query={query} bills={query.data?.bills} title={query.data ? `Bills of ${query.data.userName}` : 'Bills'}
            heading={() => <h2 className={own.always}>All months</h2>} byMonth none={unknown ? 'This user does not exist.' : 'No bills yet.'} unknown={unknown}
            action={() => <Button kind="quiet" to="/admin/billing">Show all users</Button>} />
    );
}

function OfMonth({ wanted, onMonth }) {
    const query = useBillsOfMonth(wanted);
    const month = wanted ?? query.data?.month;
    // While another month is loading, `data` is still the one before
    const bills = query.data?.month === month ? query.data?.bills : undefined;
    return (
        <Bills query={query} bills={bills} title="Billing" month={month} none="No bills for this month yet."
            heading={(leave) => month && (
                <MonthSwitch month={month} months={query.data?.months ?? []} onChange={(other) => { leave(); onMonth(other); }} />
            )}
            action={(busy, onCreate) => <Button disabled={busy || !month} onClick={onCreate}>Create bills</Button>} />
    );
}

/**
 * `bills` is undefined while they are loading. With `byMonth` they all belong to one user, and the list says the month
 * instead of the name. `month` is the one to create bills for.
 */
function Bills({ query, bills, title, heading, action, month, byMonth, none, unknown }) {
    const wide = useMedia(WIDE);
    const tablet = useMedia(TABLET);
    const roomy = useMedia(ROOMY) && !byMonth;
    const [filter, setFilter] = useState('');
    const [find, setFind] = useState('');
    const { task, done, problem, ended, busy, clear, start, close, send } = useTask();

    const all = (bills ?? []).map(describe);
    const list = all.filter((bill) => matches(bill, filter, find));
    // A bill that is paid leaves the list "Paid soon", but what the admin reads must not turn into another one
    const [open, setPicked] = usePicked(list, wide, all);
    const creating = task?.type === 'create' && task.key === month;

    const pick = (key) => { if (!busy) { clear(); setPicked(key); } };
    const narrow = (newFilter, text) => {
        clear();
        setFilter(newFilter);
        setFind(text);
        if (!all.some((bill) => bill.key === open?.key && matches(bill, newFilter, text))) setPicked(null);
    };
    const show = (key) => { setFilter(''); setFind(''); setPicked(key); };
    const change = ({ key, billId, who, amount }, way) => send({
        type: way, key,
        send: () => postRequest(`/admin/bills/${billId}/${way}`, {}),
        said: () => ({
            collect: `${amount} collected from the wallet of ${who}.`,
            remind: `${who} was reminded.`,
            void: `The duplicate bill of ${who} is cancelled.`,
        })[way],
        then: () => show(way === 'void' ? null : key),
    });
    const create = (perVehicle) => send({
        type: 'create', key: 'create',
        send: () => postRequest('/admin/bills', { month, perVehicle }, SLOW),
        said: (answer) => created(month, answer),
        then: () => show(null),
        lost: 'The server did not answer. Check the list before you try again. No trip is ever billed twice.',
    });

    const shownKey = creating ? 'create' : open?.key;
    const problemHere = problem && problem.key === shownKey ? problem.text : '';
    const formTitle = creating && `Create bills for ${monthName(month)}`;
    const columns = [byMonth ? 'Month' : 'Person', { name: 'Bill', end: true }, roomy && { name: 'Wallet', end: true }, tablet && 'Status'];
    const details = creating ? <CreateForm month={month} busy={busy} problem={problemHere} onCancel={close} onSend={create} /> : open && (
        <BillDetails key={`${open.key} ${open.kind} ${open.canRemind}`} bill={open} changed={Boolean(ended) && ended !== 'create'}
            busy={busy} done={wide ? '' : done} problem={problemHere} onChange={(way) => change(open, way)} />
    );
    return (
        <AdminPage title={title} done={done} problem={problem && !problemHere ? problem.text : ''}
            search={byMonth ? undefined : { label: 'Name', value: find, onChange: (text) => narrow(filter, text) }}
            action={action(busy, () => start({ type: 'create', key: month }))}
            summary={!unknown && (
                <section aria-label={byMonth ? 'All months' : 'Month'} className={own.band}>
                    {heading(() => { clear(); setFilter(''); setPicked(null); })}
                    <dl>{totalsOf(all).map(([name, sum]) => <div key={name}><dt>{name}</dt><dd>{bills ? sum : '₹ …'}</dd></div>)}</dl>
                </section>
            )}
            filters={!unknown && <Filters label="Status" value={filter} onChange={(value) => narrow(value, find)} options={filtersFor(all)} />}>
            <div>
                {!unknown && <Failed queries={[query]} />}
                {!bills && !query.isError && <p className={styles.none}>Loading the bills…</p>}
                {list.length > 0 && (
                    <PickTable key={`${month} ${filter}`} columns={columns.filter(Boolean)} picked={creating ? null : open?.key} onPick={pick}
                        rows={list.map((bill) => ({
                            key: bill.key, title: byMonth ? monthAndYear(bill.month) : bill.who,
                            note: tablet ? bill.sub : bill.status, problem: !tablet && bill.problem,
                            cells: [bill.amount, roomy && bill.wallet, tablet && <span className={colourOf(bill)}>{bill.status}</span>].filter(Boolean),
                        }))} />
                )}
                {(bills || unknown) && list.length === 0 && <p className={styles.none}>{all.length ? 'No bill matches.' : none}</p>}
            </div>
            {details && (wide
                ? <Picked label={formTitle || 'Selected bill'}><h2 className={styles.title}>{formTitle || open.amount}</h2>{details}</Picked>
                : (
                    <Dialog key={shownKey} title={formTitle || open.amount}
                        onClose={() => { if (!busy) { if (creating) close(); else pick(null); } }}>{details}</Dialog>
                ))}
        </AdminPage>
    );
}

function BillDetails({ bill, changed, busy, done, problem, onChange }) {
    const { userId, who, known, month, kind, effect, facts, canCollect, canRemind } = bill;
    const settled = useSettled();
    const line = useRef(null);
    const justChanged = useRef(changed);

    // The button that had the focus is gone
    useEffect(() => { if (justChanged.current) line.current?.focus(); }, []);

    const press = (way) => ({ disabled: busy, onClick: () => { if (settled()) onChange(way); } });
    return (
        <div className={styles.details}>
            <p ref={line} tabIndex={-1} className={`${styles.status} ${styles.soft}`}>{who}, {monthAndYear(month)}</p>
            {done && <p role="status" className={styles.done}>{done}</p>}
            <Facts facts={facts} />
            <p className={styles.text}>{effect}</p>
            {problem && <p role="alert" className={styles.problem}>{problem}</p>}
            <div className={styles.actions}>
                {canCollect && <Button {...press('collect')}>Collect now</Button>}
                {canRemind && <Button kind={canCollect ? 'quiet' : 'main'} {...press('remind')}>Send reminder</Button>}
                {kind === 'DUPLICATE' && <Button kind="danger" {...press('void')}>Cancel this bill</Button>}
                {known && <Button kind="quiet" to="/admin/users" state={{ open: String(userId) }}>See user</Button>}
            </div>
        </div>
    );
}

const WAYS = [{ value: 'person', label: 'One per person' }, { value: 'vehicle', label: 'One per vehicle' }];

/** Shows what would be billed first. `onSend` gets whether each vehicle has a bill of its own. */
function CreateForm({ month, busy, problem, onCancel, onSend }) {
    const unbilled = useUnbilled(month);
    const [way, setWay] = useState('person');
    const people = unbilled.data?.length;
    const perVehicle = way === 'vehicle';
    const { count, facts } = preview(unbilled.data ?? [], perVehicle);
    const submit = (event) => {
        event.preventDefault();
        if (!busy && count > 0) onSend(perVehicle);
    };
    return (
        <form onSubmit={submit} className={styles.form}>
            <Failed queries={[unbilled]} />
            {unbilled.isPending && <p className={styles.text}>Looking for trips without a bill…</p>}
            {people === 0 && <p className={styles.text}>All trips of {monthName(month)} are on a bill already.</p>}
            {people > 0 && (
                <>
                    <p className={`${styles.status} ${styles.soft}`}>{people === 1 ? '1 person has' : `${people} people have`} trips without a bill</p>
                    <Facts facts={facts} />
                    <div className={own.ways}><Filters label="How" value={way} options={WAYS} onChange={(value) => { if (!busy) setWay(value); }} /></div>
                </>
            )}
            <p className={styles.text}>SHUTS does this by itself on the 1st of each month, if it is running then. Nobody is billed twice for a trip.</p>
            {people > 0
                ? <FormEnd busy={busy} problem={problem} label={busy ? 'Creating…' : `Create ${billCount(count)}`} onCancel={onCancel} />
                : <div className={styles.buttons}><Button kind="quiet" onClick={onCancel}>Close</Button></div>}
        </form>
    );
}
