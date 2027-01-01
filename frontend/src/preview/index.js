import { AxiosError } from 'axios';
import api, { SESSION_KEY } from '../services/api';
import guest from './data/guest.json';

/**
 * The preview is the website without a backend: `npm run build:preview`. Every request is answered from recorded
 * sample data in `data/`, and nothing can be changed. Record it again with scripts/record-preview.mjs when the
 * backend sends something new.
 */
const ACCOUNTS = guest.answers['/auth/demo'];
const DATA = { user: () => import('./data/user.json'), admin: () => import('./data/admin.json') };
const loaded = {};

const session = () => JSON.parse(sessionStorage.getItem(SESSION_KEY));

/** What the backend answered to this role. A copy, because notifications can be marked as read. */
const answersFor = async (role) => {
    loaded[role] ??= structuredClone((await DATA[role]()).default.answers);
    return loaded[role];
};

const logIn = async ({ email, password }) => {
    const account = ACCOUNTS.find((a) => a.email === email.toLowerCase() && a.password === password);
    if (!account) return [401, { message: 'This preview only has the sample login shown above.' }];
    return [200, (await answersFor(account.role))['/auth/me']];
};

const markRead = async (url) => {
    const answers = await answersFor('user');
    const id = url.match(/^\/notifications\/(\d+)\/read$/)?.[1];
    const [, notes] = Object.entries(answers).find(([path]) => /^\/notifications\/user\/\d+$/.test(path));
    notes.filter((note) => !id || String(note.id) === id).forEach((note) => { note.read = true; });
    return [200, {}];
};

const answer = async ({ method, url, data }) => {
    if (url === '/auth/login') return logIn(JSON.parse(data));
    if (url === '/auth/logout') return [204, ''];
    if (url === '/auth/me') return session() ? [200, session()] : [204, ''];
    if (url === '/auth/demo') return [200, ACCOUNTS];
    if (method === 'put' && url.startsWith('/notifications/')) return markRead(url);
    if (method !== 'get') return [400, { message: 'This is only a preview, so nothing is sent or changed.' }];
    if (!session()) return [401, { message: 'Please log in.' }];

    const answers = await answersFor(session().role);
    if (url.endsWith('/unread-count')) {
        return [200, { count: answers[url.replace('/unread-count', '')].filter((note) => !note.read).length }];
    }
    const found = answers[url.replace(/\?trips=\d+$/, '')];
    return found ? [200, structuredClone(found)] : [404, { message: 'This is not part of the preview.' }];
};

api.defaults.adapter = async (config) => {
    const [status, data] = await answer(config);
    const response = { status, data, statusText: '', headers: {}, config, request: null };
    if (status < 400) return response;
    throw new AxiosError(`Preview answered ${status}`, AxiosError.ERR_BAD_REQUEST, config, null, response);
};

// The data belongs to the moment it was recorded, so the pages must think it is that moment. It has no time zone.
const RealDate = Date;
const ahead = new RealDate(guest.recordedAt) - RealDate.now();
const now = () => RealDate.now() + ahead;
globalThis.Date = new Proxy(RealDate, {
    construct: (target, args) => (args.length ? new target(...args) : new target(now())),
    get: (target, name) => (name === 'now' ? now : Reflect.get(target, name)),
});
