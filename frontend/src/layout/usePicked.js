import { useEffect, useState } from 'react';

/**
 * The picked entry of a list whose entries have a `key`, and a function to pick another one by its key.
 * On wide screens there is always one, at first the top one.
 */
export default function usePicked(list, wide) {
    const [picked, setPicked] = useState(null);
    const open = list.find((entry) => entry.key === picked) ?? (wide ? list[0] : undefined);

    // Without this, an entry that arrives in the meantime would replace the top one while the admin reads it
    useEffect(() => {
        if (wide && open && open.key !== picked) setPicked(open.key);
    }, [wide, open, picked]);

    return [open, setPicked];
}
