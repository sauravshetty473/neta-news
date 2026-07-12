import { useNetaStore } from '../store.js';

const SENTIMENT_CLASS = {
  positive: 'badge-pos',
  negative: 'badge-neg',
  mixed: 'badge-mix',
  neutral: 'badge-neu',
};

export default function SummaryCard() {
  const selected = useNetaStore((s) => s.selected);
  const summary = useNetaStore((s) => s.summary);
  const loading = useNetaStore((s) => s.loading);

  return (
    <div className="card">
      <h2>Trending now{selected ? ` — ${selected.name}` : ''}</h2>
      {loading && <div className="empty">Loading…</div>}
      {!loading && !summary && (
        <div className="empty">
          No summary yet — the processor generates one every cycle.
        </div>
      )}
      {!loading && summary && (
        <>
          <div className="headline-summary">
            {summary.summary.one_line_summary}
            <span
              className={`badge ${SENTIMENT_CLASS[summary.summary.overall_sentiment] ?? 'badge-neu'}`}
            >
              {summary.summary.overall_sentiment}
            </span>
          </div>
          <div className="meta">
            Based on {summary.article_count} articles · generated{' '}
            {new Date(summary.generated_at).toLocaleString()}
          </div>
        </>
      )}
    </div>
  );
}
