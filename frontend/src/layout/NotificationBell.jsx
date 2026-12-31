import { useQuery, useQueryClient } from '@tanstack/react-query';
import { getSession } from '../services/auth';
import { getRequest, putRequest } from '../services/api';
import Icon from '../ui/icons';
import Popover from '../ui/Popover';
import styles from './NotificationBell.module.css';

export default function NotificationBell() {
    const userId = getSession()?.userId;
    const queryClient = useQueryClient();
    const key = ['user', userId, 'notifications'];

    const { data: unread = 0 } = useQuery({
        queryKey: [...key, 'unread'],
        queryFn: async () => (await getRequest(`/notifications/user/${userId}/unread-count`)).count,
        refetchInterval: 30_000,
    });
    const list = useQuery({
        queryKey: [...key, 'list'],
        queryFn: () => getRequest(`/notifications/user/${userId}`),
        enabled: false, // loaded when the panel opens
    });

    const markRead = (endpoint) => putRequest(endpoint, {})
        .then(() => { list.refetch(); return queryClient.invalidateQueries({ queryKey: [...key, 'unread'] }); })
        .catch(() => { /* it stays unread, which the list shows */ });

    return (
        <Popover label={unread ? `Notifications, ${unread} new` : 'Notifications'} title="Notifications" onOpen={list.refetch}
            button={<><Icon name="bell" />{unread > 0 && <span className={styles.dot} />}</>}>
            <div className={styles.head}>
                <h2>Notifications</h2>
                {unread > 0 && (
                    <button type="button" onClick={() => markRead(`/notifications/user/${userId}/read-all`)}>Mark all as read</button>
                )}
            </div>
            {list.data?.map((note) => (
                <article key={note.id} className={note.read ? styles.note : `${styles.note} ${styles.unread}`}>
                    <h3>{note.title}</h3>
                    <p>{note.message}</p>
                    <div className={styles.foot}>
                        <time dateTime={note.createdAt}>{new Date(note.createdAt).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })}</time>
                        {!note.read && <button type="button" onClick={() => markRead(`/notifications/${note.id}/read`)}>Mark as read</button>}
                    </div>
                </article>
            ))}
            {list.data?.length === 0 && <p className={styles.empty}>No notifications yet.</p>}
            {list.isError && !list.data && <p role="alert" className={styles.empty}>Notifications could not be loaded. Close this and try again.</p>}
        </Popover>
    );
}
