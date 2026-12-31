const wheel = (x, r) => `M${x - r} ${21.5 - r}a${r} ${r} 0 1 0 ${2 * r} 0a${r} ${r} 0 1 0 ${-2 * r} 0z`;

const SIDE = {
    CAR: {
        name: 'Car',
        body: 'M2 18V13q0-2 2-2.5l4-1 4-5q1-1.5 3-1.5h7q2 0 3.5 1.5l4.5 5 3 .8q2 .6 2 2.7V18z',
        wheels: wheel(9, 4) + wheel(27, 4),
        light: 'M11 9.5h6V5.5h-2.5q-1 0-1.6.8zM19 9.5h7.5l-2.8-3.2q-.7-.8-1.7-.8h-3z',
    },
    BIKE: {
        name: 'Bike',
        body: 'M3 8.5h9.5l3-2h6L20.6 4H18V2h4.2l6.6 13.6-2 1L24.5 12l-3.5 5.5h-7.5L11 12.5 9 17.5 7 16.5 9 11H5z',
        wheels: wheel(7, 4.8) + wheel(28.5, 4.8),
        light: 'M5 16.7a2 2 0 1 0 4 0a2 2 0 1 0-4 0zM26.5 16.7a2 2 0 1 0 4 0a2 2 0 1 0-4 0z',
    },
    TRUCK: {
        name: 'Truck',
        body: 'M1 2h21v16H1zM23 6.5h5.5q1 0 1.6.9l3.9 5.1q.5.7.5 1.6V18H23z',
        wheels: wheel(8, 4) + wheel(28, 4),
        light: 'M25 8.5h3l3 4H25z',
    },
    BUS: {
        name: 'Bus',
        body: 'M1 5q0-3 3-3h26q3 0 3.5 3l1 7V18H1z',
        wheels: wheel(8, 4) + wheel(28, 4),
        light: 'M4 5h5v5H4zM11 5h5v5h-5zM18 5h5v5h-5zM25 5h6l.8 5H25z',
    },
};

/** A vehicle from the side. `ground` is the colour behind it, for the windows. */
export default function VehicleIcon({ type, ground = 'var(--page)' }) {
    const { name, body, wheels, light } = SIDE[type] || SIDE.CAR;
    return (
        <svg role="img" aria-label={name} width="36" height="22" viewBox="0 0 36 22" style={{ display: 'block', flex: 'none' }}>
            <path d={body} fill="currentColor" />
            <path d={wheels} fill="currentColor" stroke={ground} strokeWidth="1.5" />
            <path d={light} fill={ground} />
        </svg>
    );
}

const DARK = 'var(--asphalt)';
const LAMP = 'var(--yellow)';

const ABOVE = {
    CAR: { width: 46, shape: <>
        <rect y="1" width="46" height="22" rx="7" fill="#fff" />
        <path d="M29 3.5q6 8.5 0 17l-7-2.5V6zM7 4.500l5 2v11l-5 2q-2.5-7.5 0-15z" fill={DARK} />
        <path d="M43 4v4M43 16v4" stroke={LAMP} strokeWidth="3" />
    </> },
    BIKE: { width: 34, shape: <>
        <rect y="9.5" width="34" height="5" rx="2.5" fill="#fff" />
        <path d="M25 4v16" stroke="#fff" strokeWidth="3" strokeLinecap="round" />
        <circle cx="15" cy="12" r="5.5" fill="#fff" stroke={DARK} strokeWidth="1.5" />
        <path d="M32 10.500v3" stroke={LAMP} strokeWidth="3" />
    </> },
    TRUCK: { width: 60, shape: <>
        <rect width="42" height="24" rx="2" fill="#fff" />
        <rect x="44" y="1" width="16" height="22" rx="4" fill="#fff" />
        <path d="M51 3.500q4 8.5 0 17z" fill={DARK} />
        <path d="M58 4v4M58 16v4" stroke={LAMP} strokeWidth="3" />
    </> },
    BUS: { width: 62, shape: <>
        <rect width="62" height="24" rx="5" fill="#fff" />
        <path d="M53 3q4 9 0 18z" fill={DARK} />
        <path d="M10 6h12v12H10zM29 6h12v12H29z" fill="none" stroke={DARK} strokeWidth="1.5" />
        <path d="M60 4v4M60 16v4" stroke={LAMP} strokeWidth="3" />
    </> },
};

/** A vehicle from above, driving to the right. */
export function VehicleFromAbove({ type }) {
    const { width, shape } = ABOVE[type] || ABOVE.CAR;
    return <svg aria-hidden="true" width={width} height="24" viewBox={`0 0 ${width} 24`} style={{ display: 'block' }}>{shape}</svg>;
}
