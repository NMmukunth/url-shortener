import { useState } from 'react';
import { api, saveSession } from './api';

export default function AuthPage({ onLogin }) {
  const [mode, setMode] = useState('login'); // 'login' or 'register'
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      const data = await api(`/api/auth/${mode}`, {
        method: 'POST',
        body: { email, password },
        auth: false,
      });
      saveSession(data.token, data.email);
      onLogin(data.email);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="card auth">
      <h1>Link Shortener</h1>
      <p className="muted">Create short links, track clicks, control expiry.</p>

      <form onSubmit={handleSubmit}>
        <label>
          Email
          <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
        </label>
        <label>
          Password
          <input
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            minLength={mode === 'register' ? 8 : undefined}
            required
          />
        </label>
        {error && <p className="error">{error}</p>}
        <button disabled={busy}>{mode === 'login' ? 'Log in' : 'Create account'}</button>
      </form>

      <p className="muted">
        {mode === 'login' ? 'New here? ' : 'Already have an account? '}
        <button className="link" onClick={() => setMode(mode === 'login' ? 'register' : 'login')}>
          {mode === 'login' ? 'Register' : 'Log in'}
        </button>
      </p>
    </div>
  );
}