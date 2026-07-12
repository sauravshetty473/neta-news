import { useNetaStore } from '../store.js';

export default function SourcesChart() {
  const stats = useNetaStore((s) => s.stats);
  const sources = stats?.top_sources ?? [];
  const max = Math.max(1, ...sources.map((s) => s.count));

  return (
    <div className="card">
      <h2>Top sources (7d)</h2>
      {sources.length === 0 ? (
        <div className="empty">No data.</div>
      ) : (
        sources.map((s) => (
          <div className="hbar-row" key={s.source}>
            <div className="src-name" title={s.source}>
              {s.source}
            </div>
            <div className="track">
              <div className="fill" style={{ width: `${(s.count / max) * 100}%` }} />
            </div>
            <div className="n">{s.count}</div>
          </div>
        ))
      )}
    </div>
  );
}
