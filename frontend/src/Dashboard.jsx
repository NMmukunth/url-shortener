import { useEffect, useState } from 'react';
import { api } from './api';
import StatsPanel from './StatsPanel';

const fmt = (iso) => (iso ? new Date(iso).toLocaleDateString() : '—');
const isExpired = (iso) => iso && new Date(iso) < new Date();

export default function Dashboard({ email, onLogout }) {
  const [links, setLinks] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [url, setUrl] = useState('');
  const [alias, setAlias] = useState('');
  const [days, setDays] = useState('');
  const [created, setCreated] = useState('');
  const [selected, setSelected] = useState(null);

  async function loadLinks() {
    try {
      setLinks(await api('/api/links'));
      setError('');
    } catch (err) {
      if (err.status === 401) {
        onLogout(); // token expired or invalid
        return;
      }
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { loadLinks(); }, []);

  async function handleCreate(e) {
    e.preventDefault();
    setError('');
    setCreated('');
    try {
      const body = { url };
      if (alias.trim()) body.alias = alias.trim();
      if (days) body.expiresInDays = Number(days);
      const res = await api('/api/shorten', { method: 'POST', body });
      setCreated(res.shortUrl);
      setUrl('');
      setAlias('');
      setDays('');
      loadLinks();
    } catch (err) {
      setError(err.message);
    }
  }

  async function handleDelete(code) {
    if (!window.confirm(`Delete /${code}? Its click history is removed too.`)) return;
    try {
      await api(`/api/links/${code}`, { method: 'DELETE' });
      if (selected === code) setSelected(null);
      loadLinks();
    } catch (err) {
      if (err.status === 401) onLogout();
      else setError(err.message);
    }
  }

  function copy(text) {
    navigator.clipboard.writeText(text);
  }

  return (
    <>
      <div className="topbar">
        <h1>My Links</h1>
        <div>
          <span className="muted">{email} </span>
          <button className="secondary" onClick={onLogout}>Log out</button>
        </div>
      </div>

      <div className="card">
        <h2>Create a link</h2>
        <form onSubmit={handleCreate} className="row">
          <label>
            Long URL
            <input type="url" value={url} onChange={(e) => setUrl(e.target.value)}
                   placeholder="https://example.com/very/long/page" required />
          </label>
          <label>
            Custom alias (optional)
            <input value={alias} onChange={(e) => setAlias(e.target.value)} placeholder="my-event" />
          </label>
          <label>
            Expires in days (optional)
            <input type="number" min="1" value={days} onChange={(e) => setDays(e.target.value)} />
          </label>
          <button>Shorten</button>
        </form>
        {created && (
          <p className="success">
            Created: <a href={created} target="_blank" rel="noreferrer">{created}</a>{' '}
            <button className="link" onClick={() => copy(created)}>Copy</button>
          </p>
        )}
        {error && <p className="error">{error}</p>}
      </div>

      <div className="card">
        <h2>Your links</h2>
        {loading ? <p className="muted">Loading…</p>
          : links.length === 0 ? <p className="muted">No links yet. Create your first one above.</p>
          : (
            <div className="table-wrap">
              <table>
                <thead>
                  <tr><th>Short link</th><th>Original</th><th>Clicks</th><th>Created</th><th>Expires</th><th></th></tr>
                </thead>
                <tbody>
                  {links.map((l) => (
                    <tr key={l.shortCode}>
                      <td><a href={l.shortUrl} target="_blank" rel="noreferrer">/{l.shortCode}</a></td>
                      <td className="url" title={l.originalUrl}>{l.originalUrl}</td>
                      <td>{l.totalClicks}</td>
                      <td>{fmt(l.createdAt)}</td>
                      <td>{isExpired(l.expiresAt) ? 'Expired' : fmt(l.expiresAt)}</td>
                      <td>
                        <div className="actions">
                          <button className="secondary" onClick={() => copy(l.shortUrl)}>Copy</button>
                          <button className="secondary" onClick={() => setSelected(l.shortCode)}>Stats</button>
                          <button className="danger" onClick={() => handleDelete(l.shortCode)}>Delete</button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
      </div>

      {selected && <StatsPanel code={selected} onClose={() => setSelected(null)} />}
    </>
  );
}