import { useState } from 'react';
import { postRequest } from '../services/api';
import './AdminUsersStyles.css';

function AdminWallets() {
    // Manual Top Up State
    const [topupUserId, setTopupUserId] = useState('');
    const [topupAmount, setTopupAmount] = useState('');
    const [topupLoading, setTopupLoading] = useState(false);

    const handleManualTopup = async (e) => {
        e.preventDefault();
        if (!topupUserId || !topupAmount || topupAmount <= 0) {
            alert('Please enter valid User ID and Amount');
            return;
        }
        setTopupLoading(true);
        try {
            const res = await postRequest(`/admin/wallets/user/${topupUserId}/topup`, { amount: topupAmount });
            if (res.success) {
                alert(res.message);
                setTopupUserId('');
                setTopupAmount('');
            } else {
                alert(res.message || 'Failed to top up wallet');
            }
        } catch (e) {
            alert(e.response?.data?.message || 'Error executing manual top up.');
        } finally {
            setTopupLoading(false);
        }
    };

    return (
        <div className="page admin-users-page">
            <h2>Top-ups</h2>
            <p style={{ color: '#7f8c8d', marginTop: '-10px', marginBottom: '20px' }}>
                For money you received outside the app, for example in cash.
            </p>

            {/* Manual Top Up Form */}
            <div className="card" style={{ marginBottom: '24px', background: '#f8f9fa' }}>
                <h3 style={{ margin: '0 0 16px 0', fontSize: '16px' }}>⚡ Manual Wallet Top-Up</h3>
                <form onSubmit={handleManualTopup} style={{ display: 'flex', gap: '12px', alignItems: 'center', flexWrap: 'wrap' }}>
                    <div className="form-group" style={{ marginBottom: 0 }}>
                        <input type="number" placeholder="User ID" value={topupUserId} onChange={e => setTopupUserId(e.target.value)} required style={{ padding: '8px', width: '120px' }} />
                    </div>
                    <div className="form-group" style={{ marginBottom: 0 }}>
                        <input type="number" placeholder="Amount (₹)" value={topupAmount} onChange={e => setTopupAmount(e.target.value)} required style={{ padding: '8px', width: '150px' }} />
                    </div>
                    <button type="submit" className="btn btn-primary" disabled={topupLoading}>
                        {topupLoading ? 'Processing...' : 'Add Funds'}
                    </button>
                </form>
            </div>
        </div>
    );
}

export default AdminWallets;
