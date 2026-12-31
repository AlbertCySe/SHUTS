import { useState, lazy, useEffect } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { BrowserRouter as Router, Routes, Route, Link, Navigate, Outlet } from 'react-router-dom'
import OldLayout from './layout/OldLayout'
import UserLayout from './layout/UserLayout'
import Home from './pages/Home'
import Login from './pages/Login'
import Register from './pages/Register'
import SetPassword from './pages/SetPassword'
import Users from './pages/Users'
const AdminReports = lazy(() => import('./pages/AdminReports'));
const AdminAlerts = lazy(() => import('./pages/AdminAlerts'));
import LoadingFallback from './components/LoadingFallback';
import { restoreSession, logout } from './services/auth';
import { getRequest } from './services/api';
import './App.css';

// Lazy load major pages for code splitting and performance
const UserHome = lazy(() => import('./pages/UserHome'));
const Vehicles = lazy(() => import('./pages/Vehicles'));
const WalletBills = lazy(() => import('./pages/WalletBills'));
const AdminDashboard = lazy(() => import('./pages/AdminDashboard'));
const AdminUsers = lazy(() => import('./pages/AdminUsers'));
const AdminVehicles = lazy(() => import('./pages/AdminVehicles'));
const AdminHighways = lazy(() => import('./pages/AdminHighways'));
const TollHistory = lazy(() => import('./pages/TollHistory'));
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
                <Route element={userRole === 'user' ? <UserLayout onLogout={handleLogout} />
                    : <OldLayout userRole={userRole} pendingRequestCount={pendingRequestCount} onRequestsClick={fetchPendingCount} onLogout={handleLogout} />}>
                    <Route path="/" element={<Start userRole={userRole} />} />
                    <Route path="/user-dashboard" element={<Navigate to="/" replace />} />

                    {/* Pages that still have the old look */}
                    <Route element={userRole === 'user' ? <div className="container old-page"><Outlet /></div> : <Outlet />}>
                        <Route path="/login" element={userRole ? <Navigate to="/" replace /> : <Login setUserRole={setUserRole} />} />
                        <Route path="/register" element={<Register />} />
                        <Route path="/set-password" element={<SetPassword />} />
                        <Route path="/users" element={<ProtectedRoute userRole={userRole} allowedRoles={['user', 'admin']}><Users /></ProtectedRoute>} />
                        <Route path="/vehicles" element={<ProtectedRoute userRole={userRole} allowedRoles={['user', 'admin']}><Vehicles /></ProtectedRoute>} />
                        <Route path="/admin/reports" element={<ProtectedRoute userRole={userRole} allowedRoles={['admin']}><AdminReports /></ProtectedRoute>} />
                        <Route path="/admin/alerts" element={<ProtectedRoute userRole={userRole} allowedRoles={['admin']}><AdminAlerts /></ProtectedRoute>} />
                        <Route path="/wallet-bills" element={<ProtectedRoute userRole={userRole} allowedRoles={['user']}><WalletBills /></ProtectedRoute>} />
                        <Route path="/toll-history" element={<ProtectedRoute userRole={userRole} allowedRoles={['user']}><TollHistory /></ProtectedRoute>} />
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
function Start({ userRole }) {
    if (userRole === 'admin') return <Navigate to="/admin" replace />;
    return userRole === 'user' ? <UserHome /> : <Home />;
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
        return <Navigate to="/login" replace />;
    }
    if (allowedRoles && !allowedRoles.includes(userRole)) {
        return <Navigate to="/" replace />;
    }
    return children;
}

export default App

