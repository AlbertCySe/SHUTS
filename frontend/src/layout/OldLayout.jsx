import { Suspense } from 'react';
import { Link, Outlet } from 'react-router-dom';
import Header from '../components/Header';
import LoadingFallback from '../components/LoadingFallback';

/** Frame for guests and admins until their pages have the new look. */
export default function OldLayout({ userRole, pendingRequestCount, onRequestsClick, onLogout }) {
    return (
        <div className="app">
            <Header />
            {userRole === 'admin' ? (
                <nav className="admin-horizontal-nav">
                    <div className="admin-nav-inner">
                        <Link to="/admin" className="admin-nav-link">🛡️ Dashboard</Link>
                        <Link to="/admin/users" className="admin-nav-link">👥 Users</Link>
                        <Link to="/admin/vehicles" className="admin-nav-link">🚗 Vehicles</Link>
                        <Link to="/admin/highways" className="admin-nav-link">🛣️ Highways</Link>
                        <Link to="/admin/billing" className="admin-nav-link">💰 Billing</Link>
                        <Link to="/admin/wallets" className="admin-nav-link">💳 Wallets</Link>
                        <Link to="/admin/reports" className="admin-nav-link">📋 Reports</Link>
                        <Link to="/admin/alerts" className="admin-nav-link">🚨 Alerts</Link>
                        <Link to="/admin/profile-requests" className="admin-nav-link"
                            onClick={onRequestsClick}
                            style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
                            🔔 Requests
                            {pendingRequestCount > 0 && (
                                <span style={{
                                    display: 'inline-flex', alignItems: 'center', justifyContent: 'center',
                                    background: '#e74c3c', color: 'white',
                                    borderRadius: '10px', fontSize: '11px', fontWeight: '800',
                                    minWidth: '18px', height: '18px', padding: '0 4px',
                                    lineHeight: 1, flexShrink: 0
                                }}>{pendingRequestCount}</span>
                            )}
                        </Link>
                        <button onClick={() => onLogout().catch(() => alert('Could not log out because the server did not answer. Please try again.'))} className="admin-nav-link admin-nav-logout">🚪 Logout</button>
                    </div>
                </nav>
            ) : (
                <nav className="user-horizontal-nav">
                    <div className="user-nav-inner">
                        <Link to="/" className="user-nav-link">🏠 Home</Link>
                        {/* Guest navigation */}
                        {!userRole && (
                            <Link to="/login" className="user-nav-link user-nav-login">🔑 Login</Link>
                        )}
                    </div>
                </nav>
            )}

            <div className="container">
                <Suspense fallback={<LoadingFallback />}><Outlet /></Suspense>
            </div>

            <footer className="footer">
                <p>&copy; 2026 Smart Highway Tolling System - MCA Final Year Project</p>
            </footer>
        </div>
    );
}
