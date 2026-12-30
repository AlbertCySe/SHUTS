const LABELS = {
    OPENING: 'Balance before history began',
    RECHARGE: 'Recharge',
    TOP_UP: 'Added by admin',
    BILL: 'Toll bill',
    SAMPLE: 'Sample money',
};

const rupees = (value) => `₹${Math.abs(value).toFixed(2)}`;

function describe({ type, reference }) {
    const number = reference?.split('-')[1];
    return type === 'BILL' && number ? `Toll bill #${number}` : LABELS[type] || type;
}

function WalletHistory({ transactions }) {
    return (
        <div className="card" style={{ marginBottom: '20px' }}>
            <h3>🧾 Wallet History</h3>
            {transactions === null ? <p className="info-text">Could not load the wallet history.</p>
                : transactions.length === 0 ? <p className="info-text">No payments or recharges yet.</p> : (
                    <div className="table-responsive" style={{ maxHeight: '320px', overflowY: 'auto' }}>
                        <table className="custom-data-table">
                            <thead>
                                <tr><th>Date</th><th>Description</th><th>Amount</th><th>Balance</th></tr>
                            </thead>
                            <tbody>
                                {transactions.map(entry => (
                                    <tr key={entry.id}>
                                        <td style={{ color: '#7f8c8d', fontSize: '13px' }}>{new Date(entry.createdAt).toLocaleString('en-IN')}</td>
                                        <td>{describe(entry)}</td>
                                        <td style={{ fontWeight: 'bold', color: entry.amount < 0 ? '#c0392b' : '#27ae60' }}>
                                            {entry.amount < 0 ? '−' : '+'}{rupees(entry.amount)}
                                        </td>
                                        <td>{entry.balanceAfter < 0 ? '−' : ''}{rupees(entry.balanceAfter)}</td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                    </div>
                )}
        </div>
    );
}

export default WalletHistory;
