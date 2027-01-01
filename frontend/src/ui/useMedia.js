import { useSyncExternalStore } from 'react';

/** Whether a media query such as "(min-width: 800px)" is true, also after the window changes size */
export default function useMedia(query) {
    return useSyncExternalStore((changed) => {
        const media = window.matchMedia(query);
        media.addEventListener('change', changed);
        return () => media.removeEventListener('change', changed);
    }, () => window.matchMedia(query).matches);
}
