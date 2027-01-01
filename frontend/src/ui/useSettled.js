import { useRef } from 'react';

/** A click this soon was meant for what was there before, such as the second half of a double click. */
const TOO_SOON = 600;

/** Returns a function that tells whether the component has been there long enough for a click to be meant for it */
export default function useSettled() {
    const shownAt = useRef(Date.now());
    return () => Date.now() - shownAt.current > TOO_SOON;
}
