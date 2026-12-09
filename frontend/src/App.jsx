import { useState } from 'react';
import AuthPage from './AuthPage';
import Dashboard from './Dashboard';
import { clearSession, getEmail, getToken } from './api';

export default function App() {
  const [email, setEmail] = useState(() => (getToken() ? getEmail() : null));

  function handleLogout() {
    clearSession();
    setEmail(null);
  }

  return email
    ? <Dashboard email={email} onLogout={handleLogout} />
    : <AuthPage onLogin={setEmail} />;
}