import { useState, useEffect } from 'react';
import { getRequest, postRequest } from '../services/api';
import LoadingFallback from '../components/LoadingFallback';
import Paginator from '../components/Paginator';
import { usePagination } from '../hooks/usePagination';
import './AdminUsersStyles.css';

const TYPES = {
    INACTIVITY_ON_HIGHWAY: 'Long stop on highway',
    SUDDEN_DISCONNECTION: 'GPS signal lost',
    SUSPICIOUS_DISTANCE: 'Impossible jump',
    INACTIVE_VEHICLE: 'Inactive vehicle driving',
};

const SEVERITY_COLORS = { HIGH: '#c0392b', MEDIUM: '#b9770e', LOW: '#5d6d7e' };

function AdminAlerts() {
    const [alerts, setAlerts] = useState([]);
    const [vehicleNumbers, setVehicleNumbers] = useState({});
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState('');
    const [busy, setBusy] = useState(false);

    const fetchAlerts = async () => {
        try {
            const data = await getRequest('/admin/alerts');
            setAlerts(Array.isArray(data) ? data : []);
            setError('');
        } catch {
            setError('Could not load the alerts. Please try again.');
        } finally {
            setLoading(false);
        }
    };

    useEffect(() => {
        fetchAlerts();
        getRequest('/admin/vehicles')
            .then(list => setVehicleNumbers(Object.fromEntries(list.map(v => [v.vehicleId, v.vehicleNumber]))))
            .catch(() => {}); // the vehicle ID is shown instead
    }, []);

    const close = async (path) => {
        setBusy(true);
        try {
            await postRequest(path);
            await fetchAlerts();
        } catch (err) {
            setError(err.response?.data?.message || 'Could not close the alert. Please try again.');
        } finally {
            setBusy(false);
        }
    };

    const { page, setPage, totalPages, paged, rangeLabel } = usePagination(alerts, 10);

    if (loading) return <LoadingFallback />;

    return (
        <div className="page admin-users-page" style={{ maxWidth: '1400px' }}>
            <h2>🚨 GPS Alerts</h2>
            {error && <div className="error-message"><p>⚠️ {error}</p></div>}

            <div className="card">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
                    <h3 style={{ margin: 0 }}>Open alerts ({alerts.length})</h3>
                    <div style={{ display: 'flex', gap: '10px' }}>
                        {alerts.length > 1 && (
                            <button className="admin-btn-refresh" disabled={busy}
                                onClick={() => window.confirm('Close all open alerts?') && close('/admin/alerts/review-all')}>
                                ✓ Close all
                            </button>
                        )}
                        <button className="admin-btn-refresh" onClick={fetchAlerts} disabled={busy}>🔄 Refresh</button>
                    </div>
                </div>

                {alerts.length === 0 ? <p className="info-text">No open alerts.</p> : (
                    <div className="table-responsive">
                        <table className="custom-data-table">
                            <thead>
                                <tr><th>Last seen</th><th>Vehicle</th><th>Problem</th><th>Details</th><th>Times</th><th>Severity</th><th>Action</th></tr>
                            </thead>
                            <tbody>
                                {paged.map(alert => (
                                    <tr key={alert.id}>
                                        <td style={{ fontSize: '13px' }}>{new Date(alert.lastSeenAt).toLocaleString('en-IN')}</td>
                                        <td style={{ fontWeight: 600 }}>{vehicleNumbers[alert.vehicleId] || `Vehicle #${alert.vehicleId}`}</td>
                                        <td>{TYPES[alert.anomalyType] || alert.anomalyType}</td>
                                        <td style={{ fontSize: '13px' }}>{alert.description}</td>
                                        <td>{alert.occurrences}</td>
                                        <td style={{ fontWeight: 700, color: SEVERITY_COLORS[alert.severity] }}>{alert.severity}</td>
                                        <td>
                                            <button className="admin-btn-sm admin-btn-edit" disabled={busy}
                                                onClick={() => close(`/admin/alerts/${alert.id}/review`)}>
                                                ✓ Close
                                            </button>
                                        </td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                    </div>
                )}
                <Paginator page={page} totalPages={totalPages} rangeLabel={rangeLabel} onPageChange={setPage} />
            </div>
        </div>
    );
}

export default AdminAlerts;
