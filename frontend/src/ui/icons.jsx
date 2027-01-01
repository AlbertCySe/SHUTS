const PATHS = {
    home: 'M4 11 12 4l8 7v9h-5v-6H9v6H4z',
    trips: 'M8 3 4 21M16 3l4 18M12 4v3M12 11v3M12 18v3',
    bills: 'M6 3h12v18l-3-2-3 2-3-2-3 2zM9 8h6M9 12h6',
    vehicles: 'M4 16v-4l2-6h12l2 6v4zM4 12h16M7 16v3M17 16v3',
    left: 'M15 5l-7 7 7 7',
    right: 'M9 5l7 7-7 7',
    bell: 'M6 17V11a6 6 0 0 1 12 0v6l1.5 1.5h-15zM10 21h4',
};

/** Line icons in the colour of the text around them. Always put words next to them or an aria-label on the button. */
export default function Icon({ name, size = 24 }) {
    return (
        <svg aria-hidden="true" width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor"
            strokeWidth="2" strokeLinejoin="round" strokeLinecap="round">
            <path d={PATHS[name]} />
        </svg>
    );
}
