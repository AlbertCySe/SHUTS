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

/** This month as "2026-12" */
export const thisMonth = () => {
    const now = new Date();
    return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
};

/** "2026-12" → December 2026 */
export const monthAndYear = (month) => {
    const [year, number] = month.split('-').map(Number);
    return new Date(year, number - 1).toLocaleDateString('en-IN', { month: 'long', year: 'numeric' });
};

const clock = (date) => date.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' });

const shortDay = (date) => (date.toDateString() === new Date().toDateString() ? 'Today'
    : date.toLocaleDateString('en-IN', { day: 'numeric', month: 'short' }));

/** "21 Dec, 09:12 to 11:52", or "Today, since 09:40" while the vehicle is still driving. For lists that show the year. */
export const tripTime = ({ enteredAt, leftAt }) => {
    const from = new Date(enteredAt);
    const start = `${shortDay(from)}, `;
    if (!leftAt) return `${start}since ${clock(from)}`;
    const to = new Date(leftAt);
    const nextDay = from.toDateString() === to.toDateString() ? '' : `${shortDay(to)}, `;
    return `${start}${clock(from)} to ${nextDay}${clock(to)}`;
};

/** "today", "tomorrow, 2 January" or "on 5 January" */
export const relativeDay = (value) => {
    const midnight = (date) => new Date(date.getFullYear(), date.getMonth(), date.getDate());
    const days = Math.round((midnight(new Date(value)) - midnight(new Date())) / 86_400_000);
    if (days <= 0) return 'today';
    return days === 1 ? `tomorrow, ${day(value)}` : `on ${day(value)}`;
};
