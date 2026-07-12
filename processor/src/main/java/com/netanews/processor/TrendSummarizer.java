package com.netanews.processor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.netanews.common.Article;
import com.netanews.common.storage.Storage;
import com.netanews.processor.llm.LlmClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Periodically summarizes the recent archive per politician with an LLM and
 * writes summaries/politician=&lt;slug&gt;/latest.json. Skips politicians whose
 * article set hasn't changed since the last summary (input hash), so repeated
 * runs cost nothing.
 */
@Component
public class TrendSummarizer {

    private static final Logger log = LoggerFactory.getLogger(TrendSummarizer.class);
    private static final Pattern SLUG_IN_PATH = Pattern.compile("politician=([^/]+)/");
    private static final Pattern JSON_OBJECT = Pattern.compile("\\{.*}", Pattern.DOTALL);

    private final Storage storage;
    private final LlmClient llm;
    private final ObjectMapper mapper;
    private final int windowDays;
    private final int maxHeadlines;

    public TrendSummarizer(Storage storage,
                           LlmClient llm,
                           ObjectMapper mapper,
                           @Value("${netanews.summarizer.window-days:2}") int windowDays,
                           @Value("${netanews.summarizer.max-headlines:40}") int maxHeadlines) {
        this.storage = storage;
        this.llm = llm;
        this.mapper = mapper;
        this.windowDays = windowDays;
        this.maxHeadlines = maxHeadlines;
    }

    @Scheduled(initialDelayString = "${netanews.summarizer.initial-delay:PT20S}",
               fixedDelayString = "${netanews.summarizer.interval:PT30M}")
    public void summarizeAll() {
        Set<String> slugs = storage.list("raw").stream()
                .map(path -> {
                    Matcher m = SLUG_IN_PATH.matcher(path);
                    return m.find() ? m.group(1) : null;
                })
                .filter(s -> s != null)
                .collect(Collectors.toCollection(TreeSet::new));

        int generated = 0;
        for (String slug : slugs) {
            try {
                if (summarize(slug)) {
                    generated++;
                }
            } catch (Exception e) {
                log.error("Summarization failed for {}: {}", slug, e.getMessage());
            }
        }
        log.info("Summarizer cycle complete: {}/{} summaries (re)generated", generated, slugs.size());
    }

    /** Returns true if a new summary was generated (false = up to date / no data). */
    private boolean summarize(String slug) {
        List<Article> articles = recentArticles(slug);
        if (articles.isEmpty()) {
            return false;
        }
        String inputHash = sha256(articles.stream().map(Article::url).sorted()
                .collect(Collectors.joining("\n")));
        String summaryPath = "summaries/politician=%s/latest.json".formatted(slug);

        if (isUpToDate(summaryPath, inputHash)) {
            log.debug("{} summary up to date, skipping LLM call", slug);
            return false;
        }

        String politician = articles.getFirst().politician();
        String response = llm.complete(buildPrompt(politician, articles));
        JsonNode summary = parseSummaryJson(response);

        ObjectNode envelope = mapper.createObjectNode();
        envelope.put("politician", politician);
        envelope.put("slug", slug);
        envelope.put("generated_at", Instant.now().toString());
        envelope.put("article_count", articles.size());
        envelope.put("input_hash", inputHash);
        envelope.set("summary", summary);
        try {
            storage.putString(summaryPath, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(envelope));
        } catch (Exception e) {
            throw new IllegalStateException("Failed writing summary for " + slug, e);
        }
        log.info("Generated summary for {} ({} articles)", politician, articles.size());
        return true;
    }

    private List<Article> recentArticles(String slug) {
        LocalDate cutoff = LocalDate.now(ZoneOffset.UTC).minusDays(windowDays);
        return storage.list("raw/politician=" + slug).stream()
                .filter(path -> {
                    // path: raw/politician=<slug>/dt=YYYY-MM-DD/articles.jsonl
                    int i = path.indexOf("dt=");
                    if (i < 0) return false;
                    LocalDate dt = LocalDate.parse(path.substring(i + 3, i + 13));
                    return !dt.isBefore(cutoff);
                })
                .flatMap(path -> storage.getString(path).stream()
                        .flatMap(String::lines))
                .filter(line -> !line.isBlank())
                .map(this::parseArticle)
                .sorted(Comparator.comparing(Article::publishedAt).reversed())
                .limit(maxHeadlines)
                .toList();
    }

    private Article parseArticle(String line) {
        try {
            return mapper.readValue(line, Article.class);
        } catch (Exception e) {
            throw new IllegalStateException("Corrupt JSONL line: " + line, e);
        }
    }

    private boolean isUpToDate(String summaryPath, String inputHash) {
        return storage.getString(summaryPath)
                .map(json -> {
                    try {
                        return inputHash.equals(mapper.readTree(json).path("input_hash").asText());
                    } catch (Exception e) {
                        return false;
                    }
                })
                .orElse(false);
    }

    private String buildPrompt(String politician, List<Article> articles) {
        String headlines = articles.stream()
                .map(a -> "- [%s] %s".formatted(a.source(), a.title()))
                .collect(Collectors.joining("\n"));
        return """
                You are a neutral news analyst. Below are recent news headlines about %s.

                %s

                Respond with ONLY a JSON object (no markdown fences, no commentary) in exactly this shape:
                {
                  "top_issues": [
                    {"issue": "<3-6 word issue name>", "description": "<one neutral sentence>"}
                  ],
                  "overall_sentiment": "<positive|negative|mixed|neutral>",
                  "one_line_summary": "<one neutral sentence: what is trending for this politician right now>"
                }
                Include at most 3 top_issues, most prominent first. Be strictly neutral and factual.
                """.formatted(politician, headlines);
    }

    private JsonNode parseSummaryJson(String response) {
        // Defensive: strip anything around the JSON object (fences, preamble).
        Matcher m = JSON_OBJECT.matcher(response);
        if (!m.find()) {
            throw new IllegalStateException("LLM response contained no JSON object: " + snippet(response));
        }
        try {
            JsonNode node = mapper.readTree(m.group());
            if (!node.has("top_issues") || !node.has("one_line_summary")) {
                throw new IllegalStateException("LLM JSON missing required fields: " + snippet(response));
            }
            return node;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("LLM response was not valid JSON: " + snippet(response), e);
        }
    }

    private static String snippet(String s) {
        return s.length() > 200 ? s.substring(0, 200) + "…" : s;
    }

    private static String sha256(String input) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(input.getBytes()));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
