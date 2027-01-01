import { useId, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { useSearchParams } from 'react-router-dom';
import { postRequest, problemOf } from '../services/api';
import { getSession } from '../services/auth';
import useSend from '../services/useSend';
import Button from '../ui/Button';
import { rupees } from '../ui/format';
import SampleQr from '../ui/SampleQr';
import styles from './AddMoney.module.css';

const QUICK = [200, 500, 1000, 2000];
const MOST = 100_000; // the same limit as in the backend

const problemWith = (text, value) => {
    if (!(value > 0)) return 'Enter an amount above ₹0.';
    if (value > MOST) return 'You can add up to ₹1,00,000 at a time.';
    return /\.\d{3,}$/.test(text) ? 'Use at most two digits after the point.' : null;
};

/** A payment that is only played: an admin approves it, and then the money is in the wallet. ?amount= fills in the amount. */
export default function AddMoney() {
    const userId = getSession()?.userId;
    const queryClient = useQueryClient();
    const [address] = useSearchParams();
    const [amount, setAmount] = useState(address.get('amount') || '500');
    const [checked, setChecked] = useState(false);
    const id = useId();

    const text = amount.replace(/[\s,₹]/g, '');
    const value = Number(text);
    const problem = problemWith(text, value);

    const request = useSend({
        mutationFn: () => postRequest(`/wallets/user/${userId}/recharge-request`, { amount: value }),
        onSettled: () => queryClient.invalidateQueries({ queryKey: ['user', userId] }),
    });

    const send = () => {
        setChecked(true);
        if (!problem) request.mutate();
    };

    if (request.isSuccess) {
        return (
            <div className={styles.page}>
                <div className={styles.sign}>
                    <div role="status" className={styles.signBorder}>
                        <strong>{rupees(value)}</strong>
                        <h2>Waiting for approval</h2>
                        <p>An admin checks your payment. You get a notification when the money is in your wallet.</p>
                        <p>Reference: {request.data.upiReference}</p>
                    </div>
                </div>
                <div className={styles.send}><Button to="/">Back to home</Button></div>
            </div>
        );
    }

    const message = (checked && problem) || (request.isError && problemOf(request.error));
    return (
        <div className={styles.page}>
            <div className={styles.amount}>
                <label htmlFor={id}>Amount</label>
                <div className={styles.box}>
                    <span aria-hidden="true">₹</span>
                    <input id={id} inputMode="decimal" autoComplete="off" value={amount} aria-invalid={Boolean(checked && problem)}
                        aria-describedby={`${id}-problem`} onChange={(e) => setAmount(e.target.value)} />
                </div>
                <div role="group" aria-label="Quick amounts" className={styles.quick}>
                    {QUICK.map((quick) => (
                        <button key={quick} type="button" aria-pressed={quick === value} onClick={() => setAmount(String(quick))}>
                            ₹{quick.toLocaleString('en-IN')}
                        </button>
                    ))}
                </div>
            </div>
            <div className={styles.code}>
                <SampleQr />
                <h2>Scan with any UPI app</h2>
                <p>Demo: no real money is transferred</p>
            </div>
            <div className={styles.send}>
                <p id={`${id}-problem`} role="alert">{message}</p>
                <Button disabled={request.isPending} onClick={send}>
                    {request.isPending ? 'Sending…' : `I have paid${problem ? '' : ` ${rupees(value)}`}`}
                </Button>
            </div>
        </div>
    );
}
