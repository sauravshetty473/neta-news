import { useEffect } from 'react';
import { useNetaStore } from './store.js';
import Sidebar from './components/Sidebar.jsx';
import SummaryCard from './components/SummaryCard.jsx';
import IssuesGrid from './components/IssuesGrid.jsx';
import TrendChart from './components/TrendChart.jsx';
import SourcesChart from './components/SourcesChart.jsx';
import Headlines from './components/Headlines.jsx';

export default function App() {
  const init = useNetaStore((s) => s.init);
  const error = useNetaStore((s) => s.error);

  useEffect(() => {
    init();
  }, [init]);

  return (
    <>
      <header>
        <h1>
          Neta<em>News</em>
        </h1>
        <div className="sub">
          what's trending for your neta — live news, summarized by Claude
        </div>
      </header>

      <div className="layout">
        <Sidebar />
        <main>
          {error && <div className="card error">{error}</div>}
          <SummaryCard />
          <IssuesGrid />
          <div className="two-col">
            <TrendChart />
            <SourcesChart />
          </div>
          <Headlines />
        </main>
      </div>
    </>
  );
}
