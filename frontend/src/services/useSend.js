import { useRef } from 'react';
import { useMutation } from '@tanstack/react-query';

/**
 * Like useMutation, but nothing is sent a second time while the first is on its way. Use it for everything that changes
 * data: `isPending` only disables a button a moment later, which is too late for a fast double click.
 */
export default function useSend(options) {
    const sending = useRef(false);
    const mutation = useMutation({
        ...options,
        onSettled: async (...answer) => {
            try {
                await options.onSettled?.(...answer);
            } finally {
                sending.current = false;
            }
        },
    });
    const mutate = (...wish) => {
        if (sending.current) return;
        sending.current = true;
        mutation.mutate(...wish);
    };
    return { ...mutation, mutate };
}
