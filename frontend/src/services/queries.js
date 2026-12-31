import { useQuery } from '@tanstack/react-query';
import { getRequest } from './api';

/**
 * Data that several pages show. Pages asking for the same thing share one answer, and it is refreshed while the
 * page is visible. After a change, call queryClient.invalidateQueries({ queryKey: ['user', userId] }).
 */
const useUserData = (userId, name, endpoint, options) => useQuery({
    queryKey: ['user', userId, name],
    queryFn: () => getRequest(endpoint),
    refetchInterval: 30_000,
    ...options,
});

const noWalletYet = (error) => {
    if (error.response?.status === 404) return { balance: 0 };
    throw error;
};

export const useWallet = (userId) => useUserData(userId, 'wallet', null, {
    queryFn: () => getRequest(`/wallets/user/${userId}`).catch(noWalletYet),
});

export const useBills = (userId) => useUserData(userId, 'bills', `/bills/user/${userId}`);

export const useVehicles = (userId, options) => useUserData(userId, 'vehicles', `/users/${userId}/vehicles`, options);

/** Trips in progress first, then the newest */
export const useLatestTrips = (userId) => useUserData(userId, 'latest-trips', `/highway-usage/user/${userId}/trips?limit=10`,
    { refetchInterval: 5_000 });

export const useMonthSoFar = (userId) => useUserData(userId, 'month-so-far', `/highway-usage/user/${userId}/current-month`,
    { refetchInterval: 5_000 });
