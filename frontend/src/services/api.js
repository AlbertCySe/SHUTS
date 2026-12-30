import axios from 'axios';

export const SESSION_KEY = 'sht_user_session';

/**
 * API Service for communicating with Spring Boot backend
 * Base URL: http://localhost:8080
 */

// Create Axios instance with base configuration
const api = axios.create({
    // Same host name as the page, because the login cookie belongs to that host
    baseURL: `http://${window.location.hostname}:8080/api`,
    withCredentials: true,
    withXSRFToken: true,
    headers: {
        'Content-Type': 'application/json',
    },
    timeout: 10000, // 10 seconds timeout
});

// The backend refuses changes without the XSRF-TOKEN cookie. It is missing on a first visit and after logging out.
api.interceptors.request.use(async (config) => {
    if (config.method !== 'get' && !document.cookie.includes('XSRF-TOKEN=')) {
        await api.get('/auth/me');
    }
    return config;
});

// The server ended the session, so the browser must not act as if someone is still logged in
api.interceptors.response.use(undefined, (error) => {
    if (error.response?.status === 401 && !error.config.url.startsWith('/auth/')) {
        sessionStorage.removeItem(SESSION_KEY);
        window.location.assign('/login');
    }
    throw error;
});

/**
 * Generic GET request
 * @param {string} endpoint - API endpoint (e.g., '/users')
 * @returns {Promise} Response data or error
 */
export const getRequest = async (endpoint) => {
    try {
        const response = await api.get(endpoint);
        return response.data;
    } catch (error) {
        console.error('GET request failed:', error.message);
        throw error;
    }
};

/**
 * Generic POST request
 * @param {string} endpoint - API endpoint (e.g., '/users')
 * @param {object} data - Data to send in request body
 * @returns {Promise} Response data or error
 */
export const postRequest = async (endpoint, data) => {
    try {
        const response = await api.post(endpoint, data);
        return response.data;
    } catch (error) {
        console.error('POST request failed:', error.message);
        throw error;
    }
};

/**
 * Generic PUT request
 * @param {string} endpoint - API endpoint (e.g., '/users/1')
 * @param {object} data - Data to send in request body
 * @returns {Promise} Response data or error
 */
export const putRequest = async (endpoint, data) => {
    try {
        const response = await api.put(endpoint, data);
        return response.data;
    } catch (error) {
        console.error('PUT request failed:', error.message);
        throw error;
    }
};

/**
 * Generic PATCH request
 * @param {string} endpoint - API endpoint (e.g., '/vehicles/1/toggle-status')
 * @returns {Promise} Response data or error
 */
export const patchRequest = async (endpoint) => {
    try {
        const response = await api.patch(endpoint);
        return response.data;
    } catch (error) {
        console.error('PATCH request failed:', error.message);
        throw error;
    }
};

/**
 * Generic DELETE request
 * @param {string} endpoint - API endpoint (e.g., '/users/1')
 * @returns {Promise} Response data or error
 */
export const deleteRequest = async (endpoint) => {
    try {
        const response = await api.delete(endpoint);
        return response.data;
    } catch (error) {
        console.error('DELETE request failed:', error.message);
        throw error;
    }
};

// Export the axios instance for direct use if needed
export default api;
