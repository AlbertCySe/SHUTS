import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { postRequest } from '../services/api';
import './LoginStyles.css';

/** With a link (/set-password#token): choose a password. Without one: ask for a link by email. */
function SetPassword() {
    const navigate = useNavigate();
    const [token] = useState(() => window.location.hash.slice(1));
    const [value, setValue] = useState('');
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState('');
    const [done, setDone] = useState('');

    const handleSubmit = async (e) => {
        e.preventDefault();
        setError('');
        setLoading(true);
        try {
            const result = token
                ? await postRequest('/auth/set-password', { token, password: value })
                : await postRequest('/auth/forgot-password', { email: value });
            setDone(result.message);
        } catch (err) {
            setError(err.response?.data?.message || 'Something went wrong. Please try again.');
        } finally {
            setLoading(false);
        }
    };

    return (
        <div className="page login-page">
            <div className="login-container">
                <div className="login-card">
                    <h2 className="login-title">🔑 {token ? 'Set Your Password' : 'Get a Password Link'}</h2>

                    {error && (
                        <div className="error-message login-error">
                            <p>⚠️ {error}</p>
                        </div>
                    )}

                    {done ? (
                        <div className="success-message">
                            <p>{done}</p>
                        </div>
                    ) : (
                        <form className="login-form" onSubmit={handleSubmit}>
                            <div className="form-group">
                                <label htmlFor="value">{token ? 'New Password' : 'Email Address'}</label>
                                <input
                                    key={token ? 'password' : 'email'}
                                    id="value"
                                    type={token ? 'password' : 'email'}
                                    placeholder={token ? 'At least 8 characters' : 'Enter your registered email'}
                                    autoComplete={token ? 'new-password' : 'email'}
                                    value={value}
                                    onChange={(e) => setValue(e.target.value)}
                                    disabled={loading}
                                    required
                                />
                            </div>
                            <button type="submit" className="btn btn-primary btn-login" disabled={loading}>
                                {loading ? 'Please wait...' : token ? 'Save Password →' : 'Send Link →'}
                            </button>
                        </form>
                    )}

                    <div className="login-footer">
                        <button className="btn-link" onClick={() => navigate('/login')} type="button">
                            Back to login
                        </button>
                    </div>
                </div>
            </div>
        </div>
    );
}

export default SetPassword;
