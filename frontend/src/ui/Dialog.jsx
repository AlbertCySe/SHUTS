import { useEffect, useId, useRef } from 'react';
import styles from './Dialog.module.css';

/**
 * A question or a small form above the page: at the bottom on phones, in the middle on wide screens.
 * It is open as long as it is rendered. Escape and a click beside it call `onClose`.
 */
export default function Dialog({ title, onClose, children }) {
    const box = useRef(null);
    const opener = useRef(document.activeElement);
    const id = useId();

    useEffect(() => {
        if (!box.current.open) box.current.showModal();
        const button = opener.current;
        return () => button?.focus();
    }, []);

    return (
        <dialog ref={box} aria-labelledby={id} className={styles.dialog}
            onCancel={(e) => { e.preventDefault(); onClose(); }}
            onClick={(e) => { if (e.target === box.current) onClose(); }}>
            <div className={styles.content}>
                <h2 id={id}>{title}</h2>
                {children}
            </div>
        </dialog>
    );
}

/** The buttons at the end, next to each other */
export function DialogButtons({ children }) {
    return <div className={styles.buttons}>{children}</div>;
}
