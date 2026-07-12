package com.netanews.processor;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.netanews.common.Article;
import com.netanews.common.Slug;
import com.netanews.common.Topics;
import com.netanews.common.storage.Storage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Archives raw articles from Kafka into partitioned JSONL, Hive-style so the
 * same layout works for DuckDB locally and Athena on S3:
 *
 *   raw/politician=&lt;slug&gt;/dt=&lt;published-date&gt;/articles.jsonl
 */
@Component
public class ArticleArchiver {

    private static final Logger log = LoggerFactory.getLogger(ArticleArchiver.class);

    private final Storage storage;
    private final ObjectMapper mapper;

    public ArticleArchiver(Storage storage, ObjectMapper mapper) {
        this.storage = storage;
        this.mapper = mapper;
    }

    @KafkaListener(topics = Topics.RAW_ARTICLES, groupId = "processor")
    public void onBatch(List<Article> articles) {
        Map<String, List<Article>> byPartition = articles.stream()
                .collect(Collectors.groupingBy(this::partitionPath));

        byPartition.forEach((path, group) -> storage.appendLines(
                path,
                group.stream().map(this::toJson).toList()));

        log.info("Archived {} articles into {} partition file(s)", articles.size(), byPartition.size());
    }

    private String partitionPath(Article article) {
        LocalDate dt = LocalDate.ofInstant(article.publishedAt(), ZoneOffset.UTC);
        return "raw/politician=%s/dt=%s/articles.jsonl".formatted(Slug.of(article.politician()), dt);
    }

    private String toJson(Article article) {
        try {
            return mapper.writeValueAsString(article);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize article " + article.url(), e);
        }
    }
}
