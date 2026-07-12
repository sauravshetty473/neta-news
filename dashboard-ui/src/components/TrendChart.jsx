import { useNetaStore } from '../store.js';

export default function TrendChart() {
  const stats = useNetaStore((s) => s.stats);
  const days = stats?.mentions_per_day ?? [];
  const max = Math.max(1, ...days.map((d) => d.mentions));

  return (
    <div className="card">
      <h2>Mentions per day (7d)</h2>
      {days.length === 0 ? (
        <div className="empty">No data.</div>
      ) : (
        <>
          <div className="bars">
            {days.map((d) => (
              <div
                className="bar"
                key={d.dt}
                style={{ height: `${(d.mentions / max) * 100}%` }}
              >
                <span>{d.mentions}</span>
              </div>
            ))}
          </div>
          <div className="bar-labels">
            {days.map((d) => (
              <div key={d.dt}>{d.dt.slice(5)}</div>
            ))}
          </div>
        </>
      )}
    </div>
  );
}
