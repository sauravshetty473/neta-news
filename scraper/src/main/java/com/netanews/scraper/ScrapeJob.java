package com.netanews.scraper;

import com.netanews.common.Article;
import com.netanews.common.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically fetches news for every tracked politician and publishes
 * previously-unseen articles to the raw-articles Kafka topic.
 */
@Component
public class ScrapeJob {

    private static final Logger log = LoggerFactory.getLogger(ScrapeJob.class);

    private final NetaNewsProperties properties;
    private final GoogleNewsFeedClient feedClient;
    private final SeenUrlStore seenUrls;
    private final KafkaTemplate<String, Article> kafka;

    public ScrapeJob(NetaNewsProperties properties,
                     GoogleNewsFeedClient feedClient,
                     SeenUrlStore seenUrls,
                     KafkaTemplate<String, Article> kafka) {
        this.properties = properties;
        this.feedClient = feedClient;
        this.seenUrls = seenUrls;
        this.kafka = kafka;
    }

    @Scheduled(initialDelayString = "${netanews.scrape.initial-delay:PT5S}",
               fixedDelayString = "${netanews.scrape.interval:PT15M}")
    public void scrapeAll() {
        int published = 0;
        for (String politician : properties.politicians()) {
            for (Article article : feedClient.fetch(politician)) {
                if (seenUrls.markNew(article.url())) {
                    // Key by politician so one politician's articles stay ordered
                    // within a partition.
                    kafka.send(Topics.RAW_ARTICLES, politician, article);
                    published++;
                }
            }
        }
        kafka.flush();
        log.info("Scrape cycle complete: {} new articles published to '{}'", published, Topics.RAW_ARTICLES);
    }
}
