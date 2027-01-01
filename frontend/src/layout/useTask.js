import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { problemOf } from '../services/api';
import useSend from '../services/useSend';

/**
 * What an admin page remembers while something is done on it:
 * - task: the open form, as { type, key } with the key of the entry it belongs to. It must not move on to another entry.
 * - done: the message afterwards
 * - problem: { key, text } if the last change failed
 * - ended: the type of what was just closed or done. Its button had the focus, which needs a new place.
 *
 * `send` makes a change: { type, key, send(), said(answer), then(answer), lost }. `said` returns the message, `then`
 * runs once the page shows the new data, and `lost` is the problem to show if no answer came.
 */
export default function useTask() {
    const queryClient = useQueryClient();
    const [task, setTask] = useState(null);
    const [done, setDone] = useState('');
    const [ended, setEnded] = useState('');

    const refresh = () => queryClient.invalidateQueries({ queryKey: ['admin'] });
    const change = useSend({
        mutationFn: ({ send }) => send(),
        onSuccess: async (answer, { type, said, then }) => {
            setEnded(type); // before the list is refreshed, because the changed entry may be shown anew
            await refresh();
            setDone(said?.(answer) ?? '');
            setTask(null);
            then?.(answer);
        },
        onError: refresh, // the change may have arrived although the answer got lost
    });
    const busy = change.isPending;
    const { key, lost } = change.variables ?? {};
    const clear = () => { setDone(''); setTask(null); setEnded(''); if (!busy) change.reset(); };

    return {
        task, done, ended, busy, clear, setTask, setDone,
        problem: change.isError ? { key, text: lost && !change.error.response?.data?.message ? lost : problemOf(change.error) } : null,
        start: (next) => { clear(); setTask(next); },
        close: () => { setEnded(task?.type ?? ''); setTask(null); },
        send: (wish) => { setDone(''); change.mutate(wish); },
    };
}
