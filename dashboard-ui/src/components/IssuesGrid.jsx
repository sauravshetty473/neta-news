import { useNetaStore } from '../store.js';

export default function IssuesGrid() {
  const summary = useNetaStore((s) => s.summary);
  const issues = summary?.summary?.top_issues ?? [];

  return (
    <div className="card">
      <h2>Top issues</h2>
      <div className="issues">
        {issues.length === 0 && <div className="empty">No issues extracted.</div>}
        {issues.map((issue) => (
          <div className="issue" key={issue.issue}>
            <h3>{issue.issue}</h3>
            <p>{issue.description}</p>
          </div>
        ))}
      </div>
    </div>
  );
}
