import { useQueryClient } from '@tanstack/react-query';
import { getSession } from '../services/auth';
import Button from './Button';
import styles from './Failed.module.css';

/** Shown at the top of a page when one of its `queries` has no answer */
export default function Failed({ queries }) {
    const queryClient = useQueryClient();
    if (!queries.some((query) => query.isError)) return null;
    const again = () => queryClient.refetchQueries({ queryKey: ['user', getSession()?.userId], type: 'active' });
    return (
        <div role="alert" className={styles.failed}>
            <p className={styles.text}>The server does not answer, so this page may be out of date.</p>
            <Button kind="quiet" onClick={again}>Try again</Button>
        </div>
    );
}
