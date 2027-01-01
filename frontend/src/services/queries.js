import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { thisMonth } from '../ui/format';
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

/** Name, email, phone number and the day of registration */
export const useProfile = (userId) => useUserData(userId, 'profile', `/users/${userId}`);

/** Changes to the profile the user asked for, newest first. An admin approves or declines them. */
export const useProfileRequests = (userId) => useUserData(userId, 'profile-requests', `/profile-requests/user/${userId}`);

/** Changes to vehicles the user asked for, newest first. An admin approves or declines them. */
export const useVehicleRequests = (userId) => useUserData(userId, 'vehicle-requests', `/vehicle-requests/user/${userId}`);

/** Trips in progress first, then the newest */
export const useLatestTrips = (userId) => useUserData(userId, 'latest-trips', `/highway-usage/user/${userId}/trips?limit=10`,
    { refetchInterval: 5_000 });

export const useMonthSoFar = (userId) => useUserData(userId, 'month-so-far', `/highway-usage/user/${userId}/current-month`,
    { refetchInterval: 5_000 });

/** The months that have trips, as "2026-12", newest first */
export const useTripMonths = (userId) => useUserData(userId, 'trip-months', `/highway-usage/user/${userId}/trips/months`);

/** All trips that began in `month`, newest first. Nothing is loaded until the month is known. */
export const useTripsOfMonth = (userId, month) => useUserData(userId, `trips-${month}`,
    `/highway-usage/user/${userId}/trips?month=${month}`,
    { enabled: Boolean(month), refetchInterval: month === thisMonth() ? 5_000 : 30_000 });

/** The latest 100 movements of wallet money, newest first */
export const useTransactions = (userId) => useUserData(userId, 'transactions', `/wallets/user/${userId}/transactions`);

/** Requests to add money, newest first. An admin approves or declines them. */
export const useRecharges = (userId) => useUserData(userId, 'recharges', `/wallets/user/${userId}/recharge-requests`);

/** Admin data has keys that start with ['admin']. */
const useAdminData = (name, endpoint, options) => useQuery({
    queryKey: ['admin', name], queryFn: () => getRequest(endpoint), refetchInterval: 30_000, ...options,
});

/** Everything that waits for an admin */
export const useRequests = () => useAdminData('requests', '/admin/requests');

/** All users by name, with wallet balance, vehicles and unpaid bills */
export const useUsers = () => useAdminData('users', '/admin/users');

/** All vehicles with owner, place, alerts and requests. They move, so it is refreshed more often. */
export const useAllVehicles = () => useAdminData('vehicles', '/admin/vehicles', { refetchInterval: 10_000 });

/** All highways with prices, what was driven and earned this month, and the vehicles on them now */
export const useAllHighways = () => useAdminData('highways', '/admin/highways', { refetchInterval: 10_000 });

/** The bills of a month, or of the last one that is over, and the months there are */
export const useBillsOfMonth = (month) => useAdminData(`bills-${month ?? 'last'}`, `/admin/bills${month ? `?month=${month}` : ''}`,
    { placeholderData: keepPreviousData });

export const useBillsOfUser = (userId) => useAdminData(`bills-of-${userId}`, `/admin/users/${encodeURIComponent(userId)}/bills`,
    { retry: (count, error) => !isUnknown(error) && count < 1 });

/** Who would get a bill if the month was billed now */
export const useUnbilled = (month) => useAdminData(`unbilled-${month}`, `/admin/bills/unbilled?month=${month}`);

export const isUnknown = (error) => [400, 404].includes(error?.response?.status);

/** One vehicle with its newest `trips` trips and the kilometres on each highway */
export const useVehicle = (vehicleId, trips) => useQuery({
    queryKey: ['admin', 'vehicle', vehicleId, trips],
    queryFn: () => getRequest(`/admin/vehicles/${encodeURIComponent(vehicleId)}?trips=${trips}`),
    refetchInterval: ({ state }) => (isUnknown(state.error) ? false : 5_000),
    retry: (count, error) => !isUnknown(error) && count < 1,
    placeholderData: keepPreviousData, // while more trips are loading
});

/** The shape of a highway: `lines` of [latitude, longitude] points, one for each direction. Large, and it hardly ever changes. */
export const useRoad = (highwayId) => useQuery({
    queryKey: ['admin', 'road', highwayId], queryFn: () => getRequest(`/highways/${highwayId}/road`),
    enabled: Boolean(highwayId), staleTime: 10 * 60_000,
});
