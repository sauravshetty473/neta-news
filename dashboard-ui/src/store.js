import { create } from 'zustand';

async function getJson(url) {
  const res = await fetch(url);
  if (!res.ok) return null;
  return res.json();
}

export const useNetaStore = create((set, get) => ({
  politicians: [],   // [{name, slug}] sorted by 7d mentions
  counts: {},        // slug -> mentions (7d)
  selected: null,    // {name, slug}
  summary: null,     // LLM summary envelope
  stats: null,       // {mentions_per_day, top_sources}
  headlines: [],
  loading: false,
  error: null,

  init: async () => {
    try {
      const [politicians, overview] = await Promise.all([
        getJson('/api/politicians'),
        getJson('/api/overview?days=7'),
      ]);
      const counts = Object.fromEntries((overview ?? []).map((o) => [o.slug, o.mentions]));
      const sorted = [...(politicians ?? [])].sort(
        (a, b) => (counts[b.slug] ?? 0) - (counts[a.slug] ?? 0),
      );
      set({ politicians: sorted, counts });
      if (sorted.length > 0) {
        get().select(sorted[0]);
      }
    } catch (e) {
      set({ error: 'Failed to load politicians — is the dashboard API up?' });
    }
  },

  select: async (politician) => {
    set({ selected: politician, loading: true, error: null });
    try {
      const [summary, stats, headlines] = await Promise.all([
        getJson(`/api/politicians/${politician.slug}/summary`),
        getJson(`/api/politicians/${politician.slug}/stats?days=7`),
        getJson(`/api/politicians/${politician.slug}/headlines?limit=12`),
      ]);
      // Ignore stale responses if the user clicked elsewhere meanwhile.
      if (get().selected?.slug !== politician.slug) return;
      set({ summary, stats, headlines: headlines ?? [], loading: false });
    } catch (e) {
      if (get().selected?.slug !== politician.slug) return;
      set({ error: 'Failed to load data for ' + politician.name, loading: false });
    }
  },
}));
