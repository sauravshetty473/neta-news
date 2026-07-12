package com.netanews.scraper;

import com.netanews.common.Article;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Fetches Google News RSS results for a politician and maps entries to
 * {@link Article}s.
 */
@Component
public class GoogleNewsFeedClient {

    private static final Logger log = LoggerFactory.getLogger(GoogleNewsFeedClient.class);
    private static final String FEED_URL =
            "https://news.google.com/rss/search?q=%s&hl=en-IN&gl=IN&ceid=IN:en";

    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public List<Article> fetch(String politician) {
        String query = URLEncoder.encode("\"" + politician + "\"", StandardCharsets.UTF_8);
        URI uri = URI.create(FEED_URL.formatted(query));
        try {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .header("User-Agent", "neta-news/0.1 (+https://github.com/neta-news)")
                    .timeout(Duration.ofSeconds(20))
                    .GET()
                    .build();
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                log.warn("Google News RSS returned {} for '{}'", response.statusCode(), politician);
                return List.of();
            }
            SyndFeed feed = new SyndFeedInput().build(new XmlReader(new ByteArrayInputStream(response.body())));
            Instant scrapedAt = Instant.now();
            return feed.getEntries().stream()
                    .map(entry -> toArticle(politician, entry, scrapedAt))
                    .toList();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        } catch (Exception e) {
            log.warn("Failed to fetch/parse feed for '{}': {}", politician, e.toString());
            return List.of();
        }
    }

    private Article toArticle(String politician, SyndEntry entry, Instant scrapedAt) {
        // Google News titles look like "Headline - Source"; the source is also
        // available as a child element, but the title split is dependable enough.
        String rawTitle = entry.getTitle() == null ? "" : entry.getTitle().trim();
        String title = rawTitle;
        String source = "unknown";
        int sep = rawTitle.lastIndexOf(" - ");
        if (sep > 0) {
            title = rawTitle.substring(0, sep).trim();
            source = rawTitle.substring(sep + 3).trim();
        }
        Instant publishedAt = entry.getPublishedDate() != null
                ? entry.getPublishedDate().toInstant()
                : scrapedAt;
        return new Article(politician, title, source, entry.getLink(), publishedAt, scrapedAt);
    }
}
