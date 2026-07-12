package com.netanews.common;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.time.Instant;

/**
 * A single news article about a politician, as published on the
 * {@link Topics#RAW_ARTICLES} Kafka topic and archived as JSONL.
 *
 * Serialized with snake_case field names so the raw JSONL is directly
 * queryable by Athena/DuckDB without column mapping.
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record Article(
        String politician,
        String title,
        String source,
        String url,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant publishedAt,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant scrapedAt) {
}
