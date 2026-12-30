import { getRequest, postRequest, SESSION_KEY } from './api';

/**
 * The server decides who is logged in and what they may do, using a cookie that scripts cannot read.
 * The copy in sessionStorage only tells the pages which name and menu to show.
 */
const remember = (session) => {
    if (session?.role) {
        sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
        return session;
    }
    sessionStorage.removeItem(SESSION_KEY);
    return null;
};

/**
 * Log in as a user or an admin
 * @returns {Promise<Object>} { role, userId, name, email, phoneNumber }
 */
export const login = async (email, password) => {
    try {
        return remember(await postRequest('/auth/login', { email, password }));
    } catch (error) {
        throw new Error(error.response?.data?.message
            || 'Login failed. Please check your connection to the server.');
    }
};

/**
 * Ask the server who is logged in
 * @returns {Promise<Object|null>} Session data or null
 */
export const restoreSession = async () => {
    try {
        return remember(await getRequest('/auth/me'));
    } catch {
        return remember(null);
    }
};

/**
 * Get the session shown on the pages
 * @returns {Object|null} Session data or null if not logged in
 */
export const getSession = () => {
    const session = sessionStorage.getItem(SESSION_KEY);
    return session ? JSON.parse(session) : null;
};

/** End the session on the server and in the browser. Throws if the server could not be reached. */
export const logout = async () => {
    await postRequest('/auth/logout');
    remember(null);
};
