package com.netanews.dashboard.analytics;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Local-profile Analytics: DuckDB querying the partitioned JSONL archive
 * directly — a faithful stand-in for Athena (same SQL over the same layout).
 */
@Component
@Profile("!aws")
public class DuckDbAnalytics implements Analytics {

    private static final Logger log = LoggerFactory.getLogger(DuckDbAnalytics.class);

    private final String root;

    public DuckDbAnalytics(@Value("${netanews.storage.root:data}") String root) {
        this.root = root;
    }

    private String glob(String slug) {
        String politician = slug == null ? "*" : slug;
        return "%s/raw/politician=%s/dt=*/articles.jsonl".formatted(root, politician);
    }

    private String source(String slug) {
        return "read_json_auto('%s', format='newline_delimited', hive_partitioning=1)".formatted(glob(slug));
    }

    @Override
    public List<DailyMentions> mentionsPerDay(String slug, int days) {
        String sql = """
                SELECT dt, COUNT(*) AS mentions
                FROM %s
                WHERE CAST(dt AS DATE) >= CURRENT_DATE - INTERVAL (?) DAY
                GROUP BY dt
                ORDER BY dt
                """.formatted(source(slug));
        return query(sql, ps -> ps.setInt(1, days),
                rs -> new DailyMentions(rs.getString("dt"), rs.getLong("mentions")));
    }

    @Override
    public List<PoliticianMentions> mentionsByPolitician(int days) {
        String sql = """
                SELECT politician AS slug, COUNT(*) AS mentions
                FROM %s
                WHERE CAST(dt AS DATE) >= CURRENT_DATE - INTERVAL (?) DAY
                GROUP BY politician
                ORDER BY mentions DESC
                """.formatted(source(null));
        return query(sql, ps -> ps.setInt(1, days),
                rs -> new PoliticianMentions(rs.getString("slug"), rs.getLong("mentions")));
    }

    @Override
    public List<SourceCount> topSources(String slug, int days, int limit) {
        String sql = """
                SELECT source, COUNT(*) AS cnt
                FROM %s
                WHERE CAST(dt AS DATE) >= CURRENT_DATE - INTERVAL (?) DAY
                GROUP BY source
                ORDER BY cnt DESC
                LIMIT (?)
                """.formatted(source(slug));
        return query(sql, ps -> { ps.setInt(1, days); ps.setInt(2, limit); },
                rs -> new SourceCount(rs.getString("source"), rs.getLong("cnt")));
    }

    @Override
    public List<Headline> recentHeadlines(String slug, int limit) {
        String sql = """
                SELECT title, source, url, published_at
                FROM %s
                ORDER BY published_at DESC
                LIMIT (?)
                """.formatted(source(slug));
        return query(sql, ps -> ps.setInt(1, limit),
                rs -> new Headline(rs.getString("title"), rs.getString("source"),
                        rs.getString("url"), rs.getString("published_at")));
    }

    @FunctionalInterface
    private interface Binder {
        void bind(PreparedStatement ps) throws SQLException;
    }

    @FunctionalInterface
    private interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private <T> List<T> query(String sql, Binder binder, RowMapper<T> mapper) {
        try (Connection conn = DriverManager.getConnection("jdbc:duckdb:");
             PreparedStatement ps = conn.prepareStatement(sql)) {
            binder.bind(ps);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(mapper.map(rs));
                }
                return out;
            }
        } catch (SQLException e) {
            // read_json_auto throws if the glob matches no files (e.g. unknown
            // politician or empty archive) — treat as "no data", not an error.
            if (e.getMessage() != null && e.getMessage().contains("No files found")) {
                return List.of();
            }
            log.error("DuckDB query failed: {}", e.getMessage());
            throw new IllegalStateException("Analytics query failed", e);
        }
    }
}
