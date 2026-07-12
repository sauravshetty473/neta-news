package com.netanews.dashboard.analytics;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Manual verification hook: `java -jar dashboard.jar --netanews.analytics.smoke=true`
 * prints a few queries against the archive and exits with the web server up.
 */
@Component
@ConditionalOnProperty("netanews.analytics.smoke")
public class AnalyticsSmokeRunner implements CommandLineRunner {

    private final Analytics analytics;

    public AnalyticsSmokeRunner(Analytics analytics) {
        this.analytics = analytics;
    }

    @Override
    public void run(String... args) {
        System.out.println("=== mentions by politician (7d) ===");
        analytics.mentionsByPolitician(7).forEach(m ->
                System.out.printf("%-20s %d%n", m.slug(), m.mentions()));

        System.out.println("=== narendra-modi mentions per day (7d) ===");
        analytics.mentionsPerDay("narendra-modi", 7).forEach(d ->
                System.out.printf("%s  %d%n", d.dt(), d.mentions()));

        System.out.println("=== narendra-modi top sources (7d) ===");
        analytics.topSources("narendra-modi", 7, 5).forEach(s ->
                System.out.printf("%-30s %d%n", s.source(), s.count()));

        System.out.println("=== SMOKE OK ===");
    }
}
