package com.netanews.dashboard.analytics;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.athena.AthenaClient;
import software.amazon.awssdk.services.athena.model.GetQueryResultsResponse;
import software.amazon.awssdk.services.athena.model.QueryExecutionState;
import software.amazon.awssdk.services.athena.model.Row;

import java.util.List;
import java.util.function.Function;

/**
 * AWS-profile Analytics: Athena over the S3 archive (see sql/athena_setup.sql
 * for the external table). Queries mirror {@link DuckDbAnalytics} 1:1.
 */
@Component
@Profile("aws")
public class AthenaAnalytics implements Analytics {

    private final AthenaClient athena;
    private final String database;
    private final String table;
    private final String outputLocation;
    private final long timeoutMillis;

    public AthenaAnalytics(@Value("${netanews.athena.database:netanews}") String database,
                           @Value("${netanews.athena.table:raw_articles}") String table,
                           @Value("${netanews.athena.output-location}") String outputLocation,
                           @Value("${netanews.athena.timeout-millis:30000}") long timeoutMillis) {
        this.athena = AthenaClient.create();
        this.database = database;
        this.table = table;
        this.outputLocation = outputLocation;
        this.timeoutMillis = timeoutMillis;
    }

    @Override
    public List<DailyMentions> mentionsPerDay(String slug, int days) {
        String sql = """
                SELECT dt, COUNT(*) AS mentions FROM %s
                WHERE politician = '%s' AND date(dt) >= current_date - interval '%d' day
                GROUP BY dt ORDER BY dt
                """.formatted(table, sanitize(slug), days);
        return run(sql, row -> new DailyMentions(col(row, 0), Long.parseLong(col(row, 1))));
    }

    @Override
    public List<PoliticianMentions> mentionsByPolitician(int days) {
        String sql = """
                SELECT politician, COUNT(*) AS mentions FROM %s
                WHERE date(dt) >= current_date - interval '%d' day
                GROUP BY politician ORDER BY mentions DESC
                """.formatted(table, days);
        return run(sql, row -> new PoliticianMentions(col(row, 0), Long.parseLong(col(row, 1))));
    }

    @Override
    public List<SourceCount> topSources(String slug, int days, int limit) {
        String sql = """
                SELECT source, COUNT(*) AS cnt FROM %s
                WHERE politician = '%s' AND date(dt) >= current_date - interval '%d' day
                GROUP BY source ORDER BY cnt DESC LIMIT %d
                """.formatted(table, sanitize(slug), days, limit);
        return run(sql, row -> new SourceCount(col(row, 0), Long.parseLong(col(row, 1))));
    }

    @Override
    public List<Headline> recentHeadlines(String slug, int limit) {
        String sql = """
                SELECT title, source, url, published_at FROM %s
                WHERE politician = '%s' ORDER BY published_at DESC LIMIT %d
                """.formatted(table, sanitize(slug), limit);
        return run(sql, row -> new Headline(col(row, 0), col(row, 1), col(row, 2), col(row, 3)));
    }

    /** Slugs are already [a-z0-9-] via Slug.of, but never trust a query input. */
    private static String sanitize(String slug) {
        if (!slug.matches("[a-z0-9-]+")) {
            throw new IllegalArgumentException("Invalid slug: " + slug);
        }
        return slug;
    }

    private <T> List<T> run(String sql, Function<Row, T> mapper) {
        String queryId = athena.startQueryExecution(b -> b
                        .queryString(sql)
                        .queryExecutionContext(c -> c.database(database))
                        .resultConfiguration(r -> r.outputLocation(outputLocation)))
                .queryExecutionId();
        waitForCompletion(queryId);

        GetQueryResultsResponse results = athena.getQueryResults(b -> b.queryExecutionId(queryId));
        List<Row> rows = results.resultSet().rows();
        // First row is the column header.
        return rows.stream().skip(1).map(mapper).toList();
    }

    private void waitForCompletion(String queryId) {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (true) {
            var status = athena.getQueryExecution(b -> b.queryExecutionId(queryId))
                    .queryExecution().status();
            QueryExecutionState state = status.state();
            switch (state) {
                case SUCCEEDED -> { return; }
                case FAILED, CANCELLED -> throw new IllegalStateException(
                        "Athena query " + state + ": " + status.stateChangeReason());
                default -> {
                    if (System.currentTimeMillis() > deadline) {
                        throw new IllegalStateException("Athena query timed out: " + queryId);
                    }
                    try {
                        Thread.sleep(400);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("Interrupted waiting for Athena", e);
                    }
                }
            }
        }
    }

    private static String col(Row row, int i) {
        return row.data().get(i).varCharValue();
    }
}
