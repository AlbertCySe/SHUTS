import { useEffect, useId, useRef, useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import AdminPage, { Picked, WIDE } from '../layout/AdminPage';
import { postRequest, problemOf } from '../services/api';
import { useRequests } from '../services/queries';
import { describe, KINDS, matches } from '../services/requests';
import Button from '../ui/Button';
import Dialog, { DialogButtons } from '../ui/Dialog';
import Facts from '../ui/Facts';
import Failed from '../ui/Failed';
import Filters from '../ui/Filters';
import PickTable from '../ui/PickTable';
import useMedia from '../ui/useMedia';
import styles from './Requests.module.css';

/** A click this soon was meant for what was there before, such as the second half of a double click. */
const TOO_SOON = 600;

/** Everything that waits for an admin: recharges, vehicle and profile requests, alerts and failed payments */
export default function Requests() {
    const queryClient = useQueryClient();
    const waiting = useRequests();
    const wide = useMedia(WIDE);
    const [kind, setKind] = useState('');
    const [find, setFind] = useState('');
    const [picked, setPicked] = useState(null);
    const [done, setDone] = useState('');
    const [problem, setProblem] = useState(null); // { key, text }
    const [closingAll, setClosingAll] = useState(false);

    const all = (waiting.data ?? []).map(describe);
    const list = all.filter((request) => (!kind || request.kind === kind) && matches(request, find));
    const open = list.find((request) => request.key === picked) ?? (wide ? list[0] : undefined);

    // Without this, a request that arrives in the meantime would replace the first one while the admin reads it
    useEffect(() => {
        if (wide && open && open.key !== picked) setPicked(open.key);
    }, [wide, open, picked]);

    const refresh = () => queryClient.invalidateQueries({ queryKey: ['admin'] });
    const decide = useMutation({
        mutationFn: ({ answer, note }) => answer.send(note),
        onSuccess: (result, { request, answer, next }) => {
            setDone(answer.done(result));
            queryClient.setQueryData(['admin', 'requests'], (old) => old?.filter((other) => `${other.kind}-${other.id}` !== request.key));
            setPicked((now) => (now === request.key ? next : now));
        },
        onError: (error, { request }) => setProblem({ key: request.key, text: problemOf(error) }),
        onSettled: refresh, // also after a failure: someone else may have decided it
    });
    const closeAll = useMutation({
        mutationFn: () => postRequest('/admin/alerts/review-all', {}),
        onSuccess: (answer) => { setDone(answer.message); setClosingAll(false); },
        onSettled: refresh,
    });

    const clear = () => { setDone(''); setProblem(null); };
    const pick = (key) => { clear(); setPicked(key); };
    const answer = (request, chosen, note) => {
        clear();
        const next = list[list.indexOf(request) + 1] ?? list[0];
        decide.mutate({ request, answer: chosen, note, next: wide && next !== request ? next.key : null });
    };

    const alerts = all.filter((request) => request.kind === 'ALERT').length;
    const details = open && (
        <Details key={open.key} request={open} named={wide} busy={decide.isPending} moved={Boolean(done)}
            problem={problem?.key === open.key ? problem.text : ''} onAnswer={(...chosen) => answer(open, ...chosen)} />
    );
    const title = !waiting.data ? 'Requests' : all.length === 0 ? 'All done'
        : `${all.length} ${all.length === 1 ? 'request is' : 'requests are'} waiting`;
    return (
        <AdminPage title={title} done={done} problem={problem && problem.key !== open?.key ? problem.text : ''}
            search={{ label: 'Name or vehicle number', value: find, onChange: (text) => { clear(); setFind(text); } }}
            filters={(
                <>
                    <Filters label="Kind" value={kind} onChange={(value) => { clear(); setKind(value); }}
                        options={[{ value: '', label: 'All' }, ...KINDS].map((other) => ({
                            ...other, count: waiting.data && all.filter((request) => !other.value || request.kind === other.value).length,
                        }))} />
                    {kind === 'ALERT' && !find && alerts > 1 && (
                        <Button kind="quiet" onClick={() => { clear(); closeAll.reset(); setClosingAll(true); }}>Close all alerts</Button>
                    )}
                </>
            )}>
            <div>
                <Failed queries={[waiting]} />
                {waiting.isPending && <p className={styles.none}>Loading the requests…</p>}
                {list.length > 0 && (
                    <PickTable key={kind} columns={['Request', 'From', 'Waiting since']} picked={open?.key} onPick={pick}
                        rows={list.map(({ key, what, kindName, problem: red, who, since }) => ({ key, title: what, note: kindName, problem: red, cells: [who, since] }))} />
                )}
                {waiting.data && list.length === 0 && <p className={styles.none}>Nothing is waiting here.</p>}
            </div>
            {open && (wide ? <Picked label="Selected request">{details}</Picked>
                : <Dialog title={open.what} focusTitle onClose={() => !decide.isPending && setPicked(null)}>{details}</Dialog>)}
            {closingAll && (
                <Dialog title={`Close all ${alerts} alerts?`} onClose={() => !closeAll.isPending && setClosingAll(false)}>
                    <p className={styles.text}>They leave this list. If a problem happens again, you get a new alert.</p>
                    {closeAll.isError && <p role="alert" className={styles.problem}>{problemOf(closeAll.error)}</p>}
                    <DialogButtons>
                        <Button kind="quiet" disabled={closeAll.isPending} onClick={() => setClosingAll(false)}>Cancel</Button>
                        <Button disabled={closeAll.isPending} onClick={() => closeAll.mutate()}>Close all</Button>
                    </DialogButtons>
                </Dialog>
            )}
        </AdminPage>
    );
}

/** One request with its answers. `named`: with its name as a heading. `moved`: it follows one that was just decided. */
function Details({ request, named, busy, moved, problem, onAnswer }) {
    const { what, who, since, facts, effect, yes, no } = request;
    const id = useId();
    const [note, setNote] = useState('');
    const shownAt = useRef(Date.now());
    const heading = useRef(null);
    const follows = useRef(moved);

    // The button that had the focus is gone
    useEffect(() => { if (follows.current) heading.current?.focus(); }, []);

    const choose = (chosen) => () => { if (Date.now() - shownAt.current > TOO_SOON) onAnswer(chosen, note.trim()); };
    return (
        <div className={styles.details}>
            <div>
                {named && <h2 ref={heading} tabIndex={-1}>{what}</h2>}
                <p className={styles.soft}>{who}, {since}</p>
            </div>
            <Facts facts={facts} />
            <p className={styles.text}>{effect}</p>
            {no && (
                <div className={styles.note}>
                    <label htmlFor={id}>Note to the user (optional)</label>
                    <input id={id} value={note} maxLength={200} onChange={(e) => setNote(e.target.value)} />
                </div>
            )}
            {problem && <p role="alert" className={styles.problem}>{problem}</p>}
            <div className={styles.answers}>
                <Button disabled={busy} onClick={choose(yes)}>{yes.label}</Button>
                {no && <Button kind="danger" disabled={busy} onClick={choose(no)}>{no.label}</Button>}
            </div>
        </div>
    );
}
