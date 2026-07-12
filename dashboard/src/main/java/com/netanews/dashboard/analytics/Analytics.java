package com.netanews.dashboard.analytics;

import java.util.List;

/**
 * SQL analytics over the raw article archive. Local profile: DuckDB directly
 * over the partitioned JSONL. AWS profile: Athena over the same layout in S3.
 */
public interface Analytics {

    /** Article count per day for one politician (slug), over the last N days. */
    List<DailyMentions> mentionsPerDay(String slug, int days);

    /** Total mentions per politician (slug) over the last N days, descending. */
    List<PoliticianMentions> mentionsByPolitician(int days);

    /** Most frequent news sources for one politician over the last N days. */
    List<SourceCount> topSources(String slug, int days, int limit);

    /** Most recent headlines for one politician. */
    List<Headline> recentHeadlines(String slug, int limit);

    record DailyMentions(String dt, long mentions) {}
    record PoliticianMentions(String slug, long mentions) {}
    record SourceCount(String source, long count) {}
    record Headline(String title, String source, String url, String publishedAt) {}
}
