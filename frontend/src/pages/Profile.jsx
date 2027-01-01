import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import useLogOut from '../layout/useLogOut';
import { postRequest, problemOf } from '../services/api';
import { getSession } from '../services/auth';
import { useProfile, useProfileRequests } from '../services/queries';
import Button from '../ui/Button';
import Dialog, { DialogButtons } from '../ui/Dialog';
import Failed from '../ui/Failed';
import Field from '../ui/Field';
import { dayOrToday, monthAndYear, phoneText } from '../ui/format';
import Lines from '../ui/Lines';
import styles from './Profile.module.css';

/** What can be changed: the name in the profile, and the names in a request */
const DETAILS = [
    { key: 'name', now: 'currentName', wanted: 'requestedName', label: 'Name' },
    { key: 'email', now: 'currentEmail', wanted: 'requestedEmail', label: 'Email' },
    { key: 'phoneNumber', now: 'currentPhone', wanted: 'requestedPhone', label: 'Phone number' },
];

const changesOf = (request) => DETAILS.filter(({ now, wanted }) => request[now] !== request[wanted]);

/** "Name", "Name and email" or "Name, email and phone number" */
const changeNames = (request) => changesOf(request)
    .map(({ label }, i) => (i ? label.toLowerCase() : label)).join(', ').replace(/, ([^,]*)$/, ' and $1') || 'Nothing changed';

/** Own details, a new password, and what became of earlier changes. An admin approves every change of the details. */
export default function Profile({ onLogout }) {
    const userId = getSession()?.userId;
    const queryClient = useQueryClient();
    const profile = useProfile(userId);
    const requests = useProfileRequests(userId);
    const { logOut, problem: logOutProblem } = useLogOut(onLogout);
    const [form, setForm] = useState(null); // 'dialog' on phones, 'card' on wide screens, where it replaces the details
    const [returned, setReturned] = useState(false);

    const request = useMutation({
        mutationFn: (changes) => postRequest('/profile-requests', { userId: String(userId), ...changes }),
        // Also after a failure: the request may have arrived although the answer got lost
        onSettled: () => queryClient.invalidateQueries({ queryKey: ['user', userId] }),
    });

    const user = profile.data;
    const waiting = requests.data?.find((other) => other.status === 'PENDING');
    const earlier = requests.data?.filter((other) => other.status !== 'PENDING');

    const edit = () => {
        request.reset();
        setForm(window.matchMedia('(min-width: 800px)').matches ? 'card' : 'dialog');
    };
    const close = () => {
        if (request.isPending) return;
        setReturned(form === 'card');
        setForm(null);
    };
    const send = (changes) => request.mutate(changes, { onSuccess: () => setForm(null) });

    const details = user && (
        <DetailsForm user={user} busy={request.isPending} problem={request.isError ? problemOf(request.error) : null} onCancel={close} onSend={send} />
    );
    return (
        <div className={styles.page}>
            <div>
                <Failed queries={[profile, requests]} />
                {profile.isPending && <p className={styles.none}>Loading your profile…</p>}
                {user && (
                    <section aria-label="Your details" className={styles.details}>
                        {form === 'card' ? <><h2>Change details</h2>{details}</> : (
                            <>
                                <h2>{user.name}</h2>
                                <dl>
                                    <div><dt>Email</dt><dd>{user.email}</dd></div>
                                    <div><dt>Phone</dt><dd>{phoneText(user.phoneNumber)}</dd></div>
                                    <div><dt>User since</dt><dd>{monthAndYear(user.createdAt.slice(0, 7))}</dd></div>
                                </dl>
                                {waiting && (
                                    <div role="status" className={styles.notice}>
                                        <strong>Waiting for approval</strong>
                                        {changesOf(waiting).map(({ key, label, wanted }) => (
                                            <p key={key}>New {label.toLowerCase()}: {key === 'phoneNumber' ? phoneText(waiting[wanted]) : waiting[wanted]}</p>
                                        ))}
                                    </div>
                                )}
                                {requests.data && !waiting && <Button kind="quiet" autoFocus={returned} onClick={edit}>Change details</Button>}
                            </>
                        )}
                    </section>
                )}
            </div>
            <div>
                <Password userId={userId} />
                <section aria-labelledby="earlier" className={styles.earlier}>
                    <h2 id="earlier">Earlier changes</h2>
                    {earlier?.length === 0 && <p className={styles.none}>No changes yet.</p>}
                    {earlier && <Lines lines={earlier.map(changeLine)} />}
                </section>
                <div className={styles.leave}>
                    {logOutProblem && <p role="alert" className={styles.problem}>{logOutProblem}</p>}
                    <Button kind="quiet" onClick={logOut}>Log out</Button>
                </div>
            </div>
            {form === 'dialog' && user && <Dialog title="Change details" onClose={close}>{details}</Dialog>}
        </div>
    );
}

function changeLine(request) {
    const approved = request.status === 'APPROVED';
    const note = request.adminNotes?.trim();
    return {
        key: request.id,
        title: changeNames(request),
        note: dayOrToday(request.reviewedAt ?? request.createdAt) + (note ? `. “${note}”` : ''),
        value: approved ? 'Approved' : 'Declined',
        tone: approved ? 'good' : 'problem',
    };
}

/** `onSend` gets only what is different */
function DetailsForm({ user, busy, problem, onCancel, onSend }) {
    const [same, setSame] = useState(false);
    const submit = (event) => {
        event.preventDefault();
        const typed = new FormData(event.target);
        const changes = DETAILS.map(({ key, wanted }) => [key, wanted, typed.get(key).trim()]).filter(([key, , value]) => value !== user[key]);
        setSame(changes.length === 0);
        if (changes.length > 0 && !busy) onSend(Object.fromEntries(changes.map(([, wanted, value]) => [wanted, value])));
    };
    const field = (key) => ({ name: key, defaultValue: user[key], required: true, className: styles.input });
    return (
        <form onSubmit={submit} className={styles.form}>
            <Field label="Name" autoComplete="name" maxLength={100} autoFocus {...field('name')} />
            <Field label="Email" type="email" autoComplete="email" maxLength={100} hint="You log in with this email." {...field('email')} />
            <Field label="Phone number" type="tel" autoComplete="tel" maxLength={15} {...field('phoneNumber')} />
            <p className={styles.soft}>An admin checks every change first.</p>
            {(same || problem) && <p role="alert" className={styles.problem}>{same ? 'You have not changed anything yet.' : problem}</p>}
            <DialogButtons>
                <Button kind="quiet" disabled={busy} onClick={onCancel}>Cancel</Button>
                <Button type="submit" disabled={busy}>{busy ? 'Sending…' : 'Send request'}</Button>
            </DialogButtons>
        </form>
    );
}

function Password({ userId }) {
    const link = useMutation({ mutationFn: () => postRequest(`/users/${userId}/password-link`, {}) });
    return (
        <section aria-labelledby="password" className={styles.password}>
            <div>
                <h2 id="password">Password</h2>
                {link.isSuccess ? <p role="status" className={styles.done}>Link sent to {link.data.email}</p>
                    : link.isError ? <p role="alert" className={styles.problem}>{problemOf(link.error)}</p>
                        : <p className={styles.soft}>We email you a link to set a new one</p>}
            </div>
            {!link.isSuccess && (
                <Button kind="quiet" disabled={link.isPending} onClick={() => link.mutate()}>{link.isPending ? 'Sending…' : 'Send link'}</Button>
            )}
        </section>
    );
}
