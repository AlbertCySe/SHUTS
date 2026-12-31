const money = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' });

/** 1842.5 → ₹1,842.50 */
export const rupees = (amount) => money.format(amount || 0);

/** 139 → 139.0 km */
export const km = (distance) => `${(distance || 0).toFixed(1)} km`;

/** 21 December, with the year if it is not this year */
export const day = (value) => {
    const date = new Date(value);
    const sameYear = date.getFullYear() === new Date().getFullYear();
    return date.toLocaleDateString('en-IN', { day: 'numeric', month: 'long', ...(!sameYear && { year: 'numeric' }) });
};

/** "2026-12" → December, with the year if it is a year or more ago */
export const monthName = (month) => {
    const [year, number] = month.split('-').map(Number);
    const now = new Date();
    const monthsAgo = (now.getFullYear() - year) * 12 + now.getMonth() + 1 - number;
    return new Date(year, number - 1).toLocaleDateString('en-IN', { month: 'long', ...(monthsAgo >= 12 && { year: 'numeric' }) });
};

/** "today", "tomorrow, 2 January" or "on 5 January" */
export const relativeDay = (value) => {
    const midnight = (date) => new Date(date.getFullYear(), date.getMonth(), date.getDate());
    const days = Math.round((midnight(new Date(value)) - midnight(new Date())) / 86_400_000);
    if (days <= 0) return 'today';
    return days === 1 ? `tomorrow, ${day(value)}` : `on ${day(value)}`;
};
