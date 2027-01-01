import { useEffect, useRef, useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import AdminPage, { Picked, WIDE } from '../layout/AdminPage';
import usePicked from '../layout/usePicked';
import { postRequest, problemOf, putRequest } from '../services/api';
import { useUsers } from '../services/queries';
import { describe, STATES } from '../services/users';
import Button from '../ui/Button';
import Dialog from '../ui/Dialog';
import Facts from '../ui/Facts';
import Failed from '../ui/Failed';
import Field from '../ui/Field';
import Filters from '../ui/Filters';
import { finds, rupees } from '../ui/format';
import PickTable from '../ui/PickTable';
import useMedia from '../ui/useMedia';
import useSettled from '../ui/useSettled';
import VehicleIcon from '../ui/VehicleIcon';
import styles from './Users.module.css';

/** Room for the column with the status, and for the one with the number of vehicles */
const TABLET = '(min-width: 600px)';
const ROOMY = '(min-width: 1200px), (min-width: 800px) and (max-width: 1059.98px)';

const newLink = (userId) => postRequest(`/admin/users/${userId}/password-link`, {}).then((answer) => answer.link);

/** All users: their wallet and vehicles, adding money, a link for a password, changing and blocking an account */
export default function Users() {
    const queryClient = useQueryClient();
    const users = useUsers();
    const wide = useMedia(WIDE);
    const tablet = useMedia(TABLET);
    const roomy = useMedia(ROOMY);
    const [state, setState] = useState('');
    const [find, setFind] = useState('');
    const [done, setDone] = useState('');
    const [task, setTask] = useState(null); // { type: 'add' }, or { type: 'money' | 'edit' | 'link', key } for the user with this key
    const [ended, setEnded] = useState(''); // what was just closed or done: its button had the focus

    const all = (users.data ?? []).map(describe);
    const list = all.filter((user) => (!state || user.state === state) && finds(user.text, find));
    const [open, setPicked] = usePicked(list, wide);
    const adding = task?.type === 'add';
    const current = open && task?.key === open.key ? task : null; // a form never moves on to another user

    const close = () => { setEnded(task?.type ?? ''); setTask(null); };
    const refresh = () => queryClient.invalidateQueries({ queryKey: ['admin'] });
    const change = useMutation({
        mutationFn: ({ send }) => send(),
        onSuccess: async (answer, { type, key, said }) => {
            setEnded(type); // before the list is refreshed, because a blocked user is shown anew
            await refresh();
            setDone(said?.(answer) ?? '');
            setTask(type === 'link' ? { type, key, link: answer } : null);
            if (type === 'block') setState(''); // in a filtered list, the user would disappear
            if (type === 'add') show(answer);
        },
        onError: refresh, // the change may have arrived although the answer got lost
    });
    const busy = change.isPending;

    const clear = () => { setDone(''); setTask(null); setEnded(''); if (!busy) change.reset(); };
    const start = (next) => { clear(); setTask(next); };
    const pick = (key) => { if (!busy) { clear(); setPicked(key); } };
    const send = (wish) => { if (!busy) { setDone(''); change.mutate(wish); } };

    const add = (form) => send({
        type: 'add', key: 'add',
        send: async () => {
            const user = await postRequest('/users', form);
            // The user exists by now, so a failure here must not look as if nothing happened
            return { user, link: await newLink(user.userId).catch(() => null) };
        },
        said: ({ user, link }) => `${user.name} is added.${link ? '' : ' The password link could not be created, please try it again.'}`,
    });
    /** The new user, with the link */
    const show = ({ user, link }) => {
        const key = String(user.userId);
        setState('');
        setFind('');
        setPicked(key);
        if (link) setTask({ type: 'link', key, link });
    };

    const problem = change.isError ? problemText(change.error, change.variables.type) : '';
    const problemAt = change.isError && change.variables.key;
    const columns = ['Name', roomy && { name: 'Vehicles', end: true }, { name: 'Wallet', end: true }, tablet && 'Status'];
    const title = adding ? 'Add a user' : current?.type === 'edit' ? `Edit ${open.name}` : open?.name;
    const details = adding ? <UserForm key="add" busy={busy} problem={problemAt === 'add' ? problem : ''} onCancel={close} onSend={add} />
        : open && (
            <UserDetails key={`${open.key} ${open.blocked}`} user={open} task={current} ended={ended} busy={busy} done={wide ? '' : done}
                problem={problemAt === open.key ? problem : ''} onStart={(type) => start({ type, key: open.key })} onClose={close}
                onSend={(wish) => send({ key: open.key, ...wish })} onCopied={() => { close(); setDone('Link copied.'); }} />
        );
    const leave = () => { if (!busy) { if (current) close(); else if (adding) setTask(null); else pick(null); } };
    return (
        <AdminPage title={users.data ? `${all.length} ${all.length === 1 ? 'user' : 'users'}` : 'Users'} done={done}
            problem={problemAt && problemAt !== (adding ? 'add' : open?.key) ? problem : ''}
            search={{ label: 'Name or vehicle number', value: find, onChange: (text) => { clear(); setFind(text); } }}
            action={<Button disabled={busy} onClick={() => start({ type: 'add' })}>Add user</Button>}
            filters={(
                <Filters label="Status" value={state} onChange={(value) => { clear(); setState(value); }}
                    options={[{ value: '', label: 'All' }, ...STATES].map((other) => ({
                        ...other, count: users.data && all.filter((user) => !other.value || user.state === other.value).length,
                    }))} />
            )}>
            <div>
                <Failed queries={[users]} />
                {users.isPending && <p className={styles.none}>Loading the users…</p>}
                {list.length > 0 && (
                    <PickTable key={state} columns={columns.filter(Boolean)} picked={adding ? null : open?.key} onPick={pick}
                        rows={list.map(({ key, name, email, count, wallet, status, state: problemState }) => ({
                            key, title: name, note: tablet ? email : status, problem: !tablet && Boolean(problemState),
                            cells: [roomy && String(count), wallet, tablet && <span className={problemState ? styles.red : styles.soft}>{status}</span>].filter(Boolean),
                        }))} />
                )}
                {users.data && list.length === 0 && <p className={styles.none}>{all.length ? 'Nobody matches.' : 'There are no users yet.'}</p>}
            </div>
            {details && (wide
                ? <Picked label="Selected user"><h2 className={styles.title}>{title}</h2>{details}</Picked>
                : <Dialog key={adding ? 'add' : open.key} title={title} focusTitle={!adding} onClose={leave}>{details}</Dialog>)}
        </AdminPage>
    );
}

/** If the answer about money got lost, trying again at once could add it twice */
const problemText = (error, type) => (type === 'money' && !error.response?.data?.message
    ? 'The server did not answer. Check the wallet balance before you try again.' : problemOf(error));

function UserDetails({ user, task, ended, busy, done, problem, onStart, onClose, onSend, onCopied }) {
    const { userId, name, status, state, blocked, facts, vehicles } = user;
    const line = useRef(null);
    const justChanged = useRef(ended === 'block');

    // The button that had the focus is gone
    useEffect(() => { if (justChanged.current) line.current?.focus(); }, []);

    if (task?.type === 'edit') {
        return (
            <UserForm user={user} busy={busy} problem={problem} onCancel={onClose}
                onSend={(form) => onSend({ type: 'edit', send: () => putRequest(`/users/${userId}`, form), said: () => `${form.name} is saved.` })} />
        );
    }
    const block = (way, said) => onSend({
        type: 'block', send: () => postRequest(`/admin/users/${userId}/${way}`, {}), said: () => said,
    });
    return (
        <div className={styles.details}>
            <p ref={line} tabIndex={-1} className={`${styles.status} ${state ? styles.red : styles.soft}`}>{status}</p>
            {done && <p role="status" className={styles.done}>{done}</p>}
            <Facts facts={facts} />
            <div className={styles.vehicles}>
                <h3>Vehicles</h3>
                {vehicles.length === 0 && <p className={styles.soft}>No vehicles yet</p>}
                <ul>
                    {vehicles.map(({ type, number, note }) => (
                        <li key={number}><VehicleIcon type={type} ground="var(--panel)" /><strong>{number}</strong><span>{note}</span></li>
                    ))}
                </ul>
            </div>
            {blocked && <p className={styles.text}>{name} cannot use the app until you unblock the account. Trips are still charged.</p>}
            {task?.type === 'money' && (
                <MoneyForm busy={busy} problem={problem} onCancel={onClose} onSend={(amount) => onSend({
                    type: 'money', send: () => postRequest(`/admin/wallets/user/${userId}/topup`, { amount }),
                    said: () => `${rupees(Number(amount))} added to the wallet of ${name}.`,
                })} />
            )}
            {task?.type === 'link' && <PasswordLink name={name} link={task.link} onCopied={onCopied} onClose={onClose} />}
            {!task && problem && <p role="alert" className={styles.problem}>{problem}</p>}
            {!task && (
                <Actions blocked={blocked} ended={ended} busy={busy} onStart={onStart}
                    onLink={() => onSend({ type: 'link', send: () => newLink(userId) })}
                    onBlock={() => block('block', `${name} is blocked.`)}
                    onUnblock={() => block('unblock', `${name} can use the app again.`)} />
            )}
        </div>
    );
}

function Actions({ blocked, ended, busy, onStart, onLink, onBlock, onUnblock }) {
    const settled = useSettled();
    const press = (action) => ({ disabled: busy, onClick: () => { if (settled()) action(); } });
    if (blocked) return <div className={styles.actions}><Button {...press(onUnblock)}>Unblock account</Button></div>;
    return (
        <div className={styles.actions}>
            <Button autoFocus={ended === 'money'} {...press(() => onStart('money'))}>Add money</Button>
            <Button kind="quiet" to="/admin/billing">See bills</Button>
            <Button kind="quiet" autoFocus={ended === 'edit'} {...press(() => onStart('edit'))}>Edit</Button>
            <Button kind="quiet" autoFocus={ended === 'link'} {...press(onLink)}>Password link</Button>
            <Button kind="danger" {...press(onBlock)}>Block account</Button>
        </div>
    );
}

/** `onSend` gets the amount as plain digits, such as "1000.50" */
function MoneyForm({ busy, problem, onCancel, onSend }) {
    const submit = (event) => {
        event.preventDefault();
        if (!busy) onSend(new FormData(event.target).get('amount').replace(/[₹,\s]/g, ''));
    };
    return (
        <form onSubmit={submit} className={`${styles.form} ${styles.part}`}>
            <Field label="Amount in ₹" name="amount" inputMode="decimal" autoComplete="off" required autoFocus maxLength={12}
                hint="For money you received outside the app, for example in cash." />
            <FormEnd busy={busy} problem={problem} label="Add money" onCancel={onCancel} />
        </form>
    );
}

/** For a new user, or with `user` to change one */
function UserForm({ user, busy, problem, onCancel, onSend }) {
    const [same, setSame] = useState(false);
    const submit = (event) => {
        event.preventDefault();
        const form = Object.fromEntries([...new FormData(event.target)].map(([key, value]) => [key, value.trim()]));
        const unchanged = Boolean(user) && Object.entries(form).every(([key, value]) => value === user[key]);
        setSame(unchanged);
        if (!unchanged && !busy) onSend(form);
    };
    const field = (key) => ({ name: key, defaultValue: user?.[key], required: true, autoComplete: 'off' });
    return (
        <form onSubmit={submit} className={styles.form}>
            <Field label="Name" maxLength={100} autoFocus {...field('name')} />
            <Field label="Email" type="email" maxLength={100} hint="This is the login." {...field('email')} />
            <Field label="Phone number" type="tel" maxLength={15} {...field('phoneNumber')} />
            <p className={styles.text}>
                {user ? 'The user gets a notification about the change.' : 'Afterwards you get a link, with which the user sets a password.'}
            </p>
            <FormEnd busy={busy} problem={same ? 'You have not changed anything yet.' : problem} label={user ? 'Save' : 'Add user'} onCancel={onCancel} />
        </form>
    );
}

function FormEnd({ busy, problem, label, onCancel }) {
    return (
        <>
            {problem && <p role="alert" className={styles.problem}>{problem}</p>}
            <div className={styles.buttons}>
                <Button type="submit" disabled={busy}>{label}</Button>
                <Button kind="quiet" disabled={busy} onClick={onCancel}>Cancel</Button>
            </div>
        </>
    );
}

function PasswordLink({ name, link, onCopied, onClose }) {
    const box = useRef(null);
    const [byHand, setByHand] = useState(false);
    const copy = async () => {
        try {
            await navigator.clipboard.writeText(link);
            onCopied();
        } catch { // the browser does not allow it
            box.current.querySelector('input').select();
            setByHand(true);
        }
    };
    return (
        <div ref={box} className={`${styles.form} ${styles.part}`}>
            <Field label="Link to set a new password" readOnly value={link} onFocus={(e) => e.target.select()}
                hint={`Send it only to ${name}. It works once and for 24 hours. Earlier links no longer work.`} />
            {byHand && <p role="alert" className={styles.text}>Press Ctrl+C to copy the link.</p>}
            <div className={styles.buttons}>
                <Button autoFocus onClick={copy}>Copy link</Button>
                <Button kind="quiet" onClick={onClose}>Close</Button>
            </div>
        </div>
    );
}
