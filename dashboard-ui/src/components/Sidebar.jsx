import { useNetaStore } from '../store.js';

export default function Sidebar() {
  const politicians = useNetaStore((s) => s.politicians);
  const counts = useNetaStore((s) => s.counts);
  const selected = useNetaStore((s) => s.selected);
  const select = useNetaStore((s) => s.select);

  return (
    <nav>
      <h2>Politicians · 7d mentions</h2>
      {politicians.map((p) => (
        <button
          key={p.slug}
          className={selected?.slug === p.slug ? 'active' : ''}
          onClick={() => select(p)}
        >
          {p.name}
          <span className="count">{counts[p.slug] ?? 0}</span>
        </button>
      ))}
    </nav>
  );
}
