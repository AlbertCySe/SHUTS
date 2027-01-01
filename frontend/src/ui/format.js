const money = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' });

/** 1842.5 → ₹1,842.50 */
export const rupees = (amount) => money.format(amount || 0);

/** 139 → 139.0 km, never split over two lines */
export const km = (distance) => `${(distance || 0).toFixed(1)}\u00a0km`;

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

const isToday = (date) => date.toDateString() === new Date().toDateString();

/** "Today" or "28 December" */
export const dayOrToday = (value) => (isToday(new Date(value)) ? 'Today' : day(value));

/** "today" or "on 28 December" */
export const onDay = (value) => (isToday(new Date(value)) ? 'today' : `on ${day(value)}`);

const shortDay = (date) => (isToday(date) ? 'Today'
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

/** "31 Dec, 18:20" or "Today, 08:12". Without the time but with the year if it was almost a year ago or more. */
export const dayAndTime = (value) => {
    const date = new Date(value);
    const old = Date.now() - date > 330 * 24 * 60 * 60 * 1000;
    return old ? date.toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' }) : `${shortDay(date)}, ${clock(date)}`;
};

/** "since 09:40", with the day if the trip did not begin today */
export const since = (value) => {
    const date = new Date(value);
    return `since ${isToday(date) ? '' : `${shortDay(date)}, `}${clock(date)}`;
};

/** TN45AB1234 → TN45 AB 1234. Numbers of another form stay as they are. */
export const plateText = (number) => number.replace(/^([A-Z]{2}\d{1,2})([A-Z]{1,3})(\d{1,4})$/, '$1 $2 $3');

/** The same on one line, also where there is little room */
export const plateLine = (number) => plateText(number).replaceAll(' ', '\u00a0');

/** 9876501201 → 98765 01201 */
export const phoneText = (number) => (number ?? '').replace(/^(\d{5})(\d{5})$/, '$1 $2');

/** "today", "tomorrow" or "on 5 January" */
export const nearDay = (value) => {
    const midnight = (date) => new Date(date.getFullYear(), date.getMonth(), date.getDate());
    const days = Math.round((midnight(new Date(value)) - midnight(new Date())) / 86_400_000);
    if (days <= 0) return 'today';
    return days === 1 ? 'tomorrow' : `on ${day(value)}`;
};

/** "4 seconds ago", or like dayAndTime if it was a minute ago or more */
export const ago = (value) => {
    const seconds = Math.max(0, Math.round((Date.now() - new Date(value)) / 1000));
    if (seconds >= 60) return dayAndTime(value);
    return seconds === 1 ? '1 second ago' : `${seconds} seconds ago`;
};

/** Chennai-Bangalore Highway → Chennai-Bangalore */
export const shortHighway = (name) => name.replace(/ (Highway|Expressway)$/i, '');

/** Chennai-Bangalore Highway → ['Chennai', 'Bangalore'], where the road begins and ends. Empty if the name does not say it. */
export const townsOf = (name) => {
    const towns = shortHighway(name).split(/\s*[-–]\s*/);
    return towns.length === 2 && towns.every((town) => /^\D{3,}$/.test(town)) && towns[0] !== towns[1] ? towns : [];
};

const plain = (text) => text.toLowerCase().replace(/[\s-]/g, '');

/** Whether `typed` is in `text`. "tn45ab" is in "TN45 AB 1234". */
export const finds = (text, typed) => plain(text).includes(plain(typed));
