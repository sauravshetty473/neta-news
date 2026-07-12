import { useNetaStore } from '../store.js';

export default function Headlines() {
  const headlines = useNetaStore((s) => s.headlines);

  return (
    <div className="card">
      <h2>Recent headlines</h2>
      <ul className="headlines">
        {headlines.length === 0 && <li className="empty">No headlines.</li>}
        {headlines.map((h) => (
          <li key={h.url}>
            <a href={h.url} target="_blank" rel="noopener noreferrer">
              {h.title}
            </a>
            <span className="src">
              {h.source} · {(h.publishedAt ?? '').slice(0, 10)}
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}
