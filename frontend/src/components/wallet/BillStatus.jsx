const STATUSES = {
    PAID: { label: '✅ Paid', color: '#27ae60', background: 'rgba(39,174,96,0.12)' },
    PENDING: { label: '⏳ Pending', color: '#b9770e', background: 'rgba(243,156,18,0.15)' },
    OVERDUE: { label: '⚠️ Overdue', color: '#c0392b', background: 'rgba(231,76,60,0.12)' },
    VOID: { label: '🚫 Cancelled', color: '#5d6d7e', background: 'rgba(127,140,141,0.15)' },
};

/** Still has to be paid */
export const isUnpaid = (bill) => bill.status === 'PENDING' || bill.status === 'OVERDUE';

/** Sum of the bills that count: a cancelled bill repeated another one */
export const totalBilled = (bills) => bills
    .filter(bill => bill.status !== 'VOID')
    .reduce((sum, bill) => sum + (bill.totalAmount || 0), 0);

function BillStatus({ status }) {
    const { label, color, background } = STATUSES[status] || { ...STATUSES.PENDING, label: status };
    return (
        <span style={{ padding: '3px 10px', borderRadius: '12px', fontSize: '12px', fontWeight: 'bold', whiteSpace: 'nowrap', background, color }}>
            {label}
        </span>
    );
}

export default BillStatus;
