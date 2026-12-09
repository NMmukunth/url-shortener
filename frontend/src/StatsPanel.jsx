import { useEffect, useState } from 'react';
import { api } from './api';

export default function StatsPanel({ code, onClose }) {
  const [stats, setStats] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let cancelled = false;
    setStats(null);
    setError('');
    api(`/api/stats/${code}`)
      .then((data) => { if (!cancelled) setStats(data); })
      .catch((err) => { if (!cancelled) setError(err.message); });
    return () => { cancelled = true; };
  }, [code]);

  const max = stats ? Math.max(1, ...stats.clicksPerDay.map((d) => d.clicks)) : 1;

  return (
    <div className="card">
      <div className="topbar">
        <h2>Stats for /{code}</h2>
        <button className="secondary" onClick={onClose}>Close</button>
      </div>

      {error && <p className="error">{error}</p>}
      {!stats && !error && <p className="muted">Loading…</p>}

      {stats && (
        <>
          <p><strong>{stats.totalClicks}</strong> total clicks</p>
          {stats.clicksPerDay.length === 0 && <p className="muted">No clicks yet.</p>}
          {stats.clicksPerDay.map((d) => (
            <div className="bar-row" key={d.day}>
              <span>{d.day}</span>
              <div className="bar" style={{ width: `${(d.clicks / max) * 100}%` }} />
              <span>{d.clicks}</span>
            </div>
          ))}
        </>
      )}
    </div>
  );
}