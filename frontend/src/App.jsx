import { useState, lazy, useEffect } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { BrowserRouter as Router, Routes, Route, Link, Navigate, Outlet } from 'react-router-dom'
import GuestLayout from './layout/GuestLayout'
import OldLayout from './layout/OldLayout'
import UserLayout from './layout/UserLayout'
import Login from './pages/Login'
import Register from './pages/Register'
import SetPassword from './pages/SetPassword'
const AdminReports = lazy(() => import('./pages/AdminReports'));
const AdminAlerts = lazy(() => import('./pages/AdminAlerts'));
import LoadingFallback from './components/LoadingFallback';
import { restoreSession, logout } from './services/auth';
import { getRequest } from './services/api';
import './App.css';

// Lazy load major pages for code splitting and performance
const UserHome = lazy(() => import('./pages/UserHome'));
const Vehicles = lazy(() => import('./pages/Vehicles'));
const Profile = lazy(() => import('./pages/Profile'));
const Bills = lazy(() => import('./pages/Bills'));
const AddMoney = lazy(() => import('./pages/AddMoney'));
const AdminDashboard = lazy(() => import('./pages/AdminDashboard'));
const AdminUsers = lazy(() => import('./pages/AdminUsers'));
const AdminVehicles = lazy(() => import('./pages/AdminVehicles'));
const AdminHighways = lazy(() => import('./pages/AdminHighways'));
const Trips = lazy(() => import('./pages/Trips'));
const AdminProfileRequests = lazy(() => import('./pages/AdminProfileRequests'));
const AdminBilling = lazy(() => import('./pages/AdminBilling'));
const AdminWallets = lazy(() => import('./pages/AdminWallets'));


function App() {
    const queryClient = useQueryClient();
    const [userRole, setUserRole] = useState(null);
    const [isAuthChecking, setIsAuthChecking] = useState(true);
    const [pendingRequestCount, setPendingRequestCount] = useState(0);

    // Restore session on mount
    useEffect(() => {
        restoreSession().then((session) => {
            setUserRole(session?.role || null);
            setIsAuthChecking(false);
        });
    }, []);

    // Runs after login as well as on page load
    useEffect(() => {
        if (userRole === 'admin') fetchPendingCount();
    }, [userRole]);

    const fetchPendingCount = async () => {
        try {
            const [profileData, vehicleData] = await Promise.all([
                getRequest('/profile-requests/pending/count'),
                getRequest('/vehicle-requests/pending/count')
            ]);
            setPendingRequestCount((profileData?.count || 0) + (vehicleData?.count || 0));
        } catch { setPendingRequestCount(0); }
    };

    /** Throws if the server does not answer, because the person is then still logged in */
    const handleLogout = async () => {
        await logout();
        queryClient.clear(); // the next person on this computer must not see this data
        setUserRole(null);
    };

    if (isAuthChecking) {
        return <LoadingFallback />;
    }

    return (
        <Router>
            <Routes>
                <Route element={userRole === 'admin' ? <OldLayout pendingRequestCount={pendingRequestCount} onRequestsClick={fetchPendingCount} onLogout={handleLogout} />
                    : userRole === 'user' ? <UserLayout onLogout={handleLogout} /> : <GuestLayout />}>
                    <Route path="/" element={<Start userRole={userRole} setUserRole={setUserRole} />} />
                    <Route path="/login/:as?" element={userRole ? <Navigate to="/" replace /> : <Login setUserRole={setUserRole} />} />
                    <Route path="/register" element={<Register />} />
                    <Route path="/set-password" element={<SetPassword />} />
                    <Route path="/user-dashboard" element={<Navigate to="/" replace />} />
                    <Route path="/trips" element={<ProtectedRoute userRole={userRole} allowedRoles={['user']}><Trips /></ProtectedRoute>} />
                    <Route path="/toll-history" element={<Navigate to="/trips" replace />} />
                    <Route path="/bills" element={<ProtectedRoute userRole={userRole} allowedRoles={['user']}><Bills /></ProtectedRoute>} />
                    <Route path="/bills/add-money" element={<ProtectedRoute userRole={userRole} allowedRoles={['user']}><AddMoney /></ProtectedRoute>} />
                    <Route path="/vehicles" element={<ProtectedRoute userRole={userRole} allowedRoles={['user']}><Vehicles /></ProtectedRoute>} />
                    <Route path="/profile" element={<ProtectedRoute userRole={userRole} allowedRoles={['user']}><Profile onLogout={handleLogout} /></ProtectedRoute>} />
                    <Route path="/users" element={<Navigate to="/profile" replace />} />
                    <Route path="/wallet-bills" element={<Navigate to="/bills" replace />} />

                    {/* Pages that still have the old look */}
                    <Route element={userRole === 'admin' ? <Outlet /> : <div className="container old-page"><Outlet /></div>}>
                        <Route path="/admin/reports" element={<ProtectedRoute userRole={userRole} allowedRoles={['admin']}><AdminReports /></ProtectedRoute>} />
                        <Route path="/admin/alerts" element={<ProtectedRoute userRole={userRole} allowedRoles={['admin']}><AdminAlerts /></ProtectedRoute>} />
                        <Route path="/admin" element={<ProtectedRoute userRole={userRole} allowedRoles={['admin']}><AdminDashboard /></ProtectedRoute>} />
                        <Route path="/admin/users" element={<ProtectedRoute userRole={userRole} allowedRoles={['admin']}><AdminUsers /></ProtectedRoute>} />
                        <Route path="/admin/vehicles" element={<ProtectedRoute userRole={userRole} allowedRoles={['admin']}><AdminVehicles /></ProtectedRoute>} />
                        <Route path="/admin/highways" element={<ProtectedRoute userRole={userRole} allowedRoles={['admin']}><AdminHighways /></ProtectedRoute>} />
                        <Route path="/admin/billing" element={<ProtectedRoute userRole={userRole} allowedRoles={['admin']}><AdminBilling /></ProtectedRoute>} />
                        <Route path="/admin/wallets" element={<ProtectedRoute userRole={userRole} allowedRoles={['admin']}><AdminWallets /></ProtectedRoute>} />
                        <Route path="/admin/profile-requests" element={<ProtectedRoute userRole={userRole} allowedRoles={['admin']}><AdminProfileRequests onCountChange={setPendingRequestCount} /></ProtectedRoute>} />
                        <Route path="*" element={<NotFound />} />
                    </Route>
                </Route>
            </Routes>
        </Router>
    )
}

/** The first page depends on who is logged in */
function Start({ userRole, setUserRole }) {
    if (userRole === 'admin') return <Navigate to="/admin" replace />;
    return userRole === 'user' ? <UserHome /> : <Login setUserRole={setUserRole} />;
}

function NotFound() {
    return (
        <div className="page">
            <h2>Page not found</h2>
            <p>There is nothing at this address. <Link to="/">Go to the home page</Link></p>
        </div>
    );
}

function ProtectedRoute({ userRole, allowedRoles, children }) {
    if (!userRole) {
        return <Navigate to={allowedRoles.includes('user') ? '/login' : '/login/admin'} replace />;
    }
    if (allowedRoles && !allowedRoles.includes(userRole)) {
        return <Navigate to="/" replace />;
    }
    return children;
}

export default App

