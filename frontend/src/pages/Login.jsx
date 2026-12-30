import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { login } from '../services/auth';
import './LoginStyles.css';

function Login({ setUserRole }) {
    const navigate = useNavigate();
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState('');

    // Form inputs
    const [email, setEmail] = useState('');
    const [password, setPassword] = useState('');

    const handleLogin = async (e) => {
        e.preventDefault();
        setError('');

        if (!email.trim() || !password) {
            setError('Please fill in all fields');
            return;
        }

        try {
            setLoading(true);
            // Call backend auth
            const session = await login(email, password);

            // Update app state
            if (setUserRole) {
                setUserRole(session.role);
            }

            // Redirect appropriately
            if (session.role === 'admin') {
                navigate('/admin');
            } else {
                navigate('/user-dashboard');
            }
        } catch (err) {
            setError(err.message || 'Login failed. Please verify your credentials.');
        } finally {
            setLoading(false);
        }
    };

    return (
        <div className="page login-page">
            <div className="login-container">
                <div className="login-card">
                    <h2 className="login-title">🔐 Secure Login</h2>

                    {error && (
                        <div className="error-message login-error">
                            <p>⚠️ {error}</p>
                        </div>
                    )}

                    <form onSubmit={handleLogin} className="login-form">
                        <div className="form-group">
                            <label htmlFor="email">Email Address</label>
                            <input
                                type="email"
                                id="email"
                                placeholder="Enter your email"
                                value={email}
                                onChange={(e) => setEmail(e.target.value)}
                                disabled={loading}
                                required
                            />
                        </div>

                        <div className="form-group">
                            <label htmlFor="password">Password</label>
                            <input
                                type="password"
                                id="password"
                                placeholder="Enter your password"
                                autoComplete="current-password"
                                value={password}
                                onChange={(e) => setPassword(e.target.value)}
                                disabled={loading}
                                required
                            />
                            <small className="form-hint">
                                Used to log in with your phone number? <Link to="/set-password">Set a password first</Link>.
                            </small>
                        </div>

                        <button 
                            type="submit" 
                            className="btn btn-primary btn-login"
                            disabled={loading}
                        >
                            {loading ? 'Authenticating...' : 'Login →'}
                        </button>
                    </form>

                    <div className="login-footer">
                        <p>New to the system?</p>
                        <button
                            className="btn-link"
                            onClick={() => navigate('/register')}
                            type="button"
                        >
                            Register your vehicle
                        </button>
                        <button
                            className="btn-link"
                            onClick={() => navigate('/set-password')}
                            type="button"
                        >
                            Forgot password?
                        </button>
                    </div>
                </div>
            </div>
        </div>
    );
}

export default Login;

