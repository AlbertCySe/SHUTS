import { useEffect, useRef, useState } from 'react';
import { useLocation } from 'react-router-dom';
import styles from './Popover.module.css';

/** A round button in the header that opens a panel. Escape, a click outside and a page change close it. */
export default function Popover({ label, button, title, onOpen, children }) {
    const [open, setOpen] = useState(false);
    const box = useRef(null);
    const trigger = useRef(null);
    const { pathname } = useLocation();

    useEffect(() => setOpen(false), [pathname]);

    useEffect(() => {
        if (!open) return undefined;
        const onPointer = (e) => { if (!box.current.contains(e.target)) setOpen(false); };
        const onKey = (e) => {
            if (e.key !== 'Escape') return;
            setOpen(false);
            trigger.current.focus();
        };
        document.addEventListener('pointerdown', onPointer);
        document.addEventListener('keydown', onKey);
        return () => {
            document.removeEventListener('pointerdown', onPointer);
            document.removeEventListener('keydown', onKey);
        };
    }, [open]);

    const toggle = () => {
        if (!open) onOpen?.();
        setOpen(!open);
    };

    return (
        <div ref={box}>
            <button ref={trigger} type="button" className={styles.trigger} aria-label={label} aria-expanded={open} onClick={toggle}>
                {button}
            </button>
            {open && <section aria-label={title} className={styles.panel}>{children}</section>}
        </div>
    );
}
