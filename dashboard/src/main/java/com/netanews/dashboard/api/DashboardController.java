package com.netanews.dashboard.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.netanews.common.Slug;
import com.netanews.common.storage.Storage;
import com.netanews.dashboard.PoliticiansProperties;
import com.netanews.dashboard.analytics.Analytics;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class DashboardController {

    private final PoliticiansProperties politicians;
    private final Analytics analytics;
    private final Storage storage;
    private final ObjectMapper mapper;

    public DashboardController(PoliticiansProperties politicians,
                               Analytics analytics,
                               Storage storage,
                               ObjectMapper mapper) {
        this.politicians = politicians;
        this.analytics = analytics;
        this.storage = storage;
        this.mapper = mapper;
    }

    record Politician(String name, String slug) {}

    @GetMapping("/politicians")
    public List<Politician> politicians() {
        return politicians.politicians().stream()
                .map(name -> new Politician(name, Slug.of(name)))
                .toList();
    }

    @GetMapping("/overview")
    public List<Analytics.PoliticianMentions> overview(@RequestParam(name = "days", defaultValue = "7") int days) {
        return analytics.mentionsByPolitician(days);
    }

    @GetMapping("/politicians/{slug}/summary")
    public ResponseEntity<JsonNode> summary(@PathVariable("slug") String slug) throws Exception {
        var json = storage.getString("summaries/politician=%s/latest.json".formatted(Slug.of(slug)));
        if (json.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(mapper.readTree(json.get()));
    }

    @GetMapping("/politicians/{slug}/stats")
    public Map<String, Object> stats(@PathVariable("slug") String slug,
                                     @RequestParam(name = "days", defaultValue = "7") int days) {
        String safe = Slug.of(slug);
        return Map.of(
                "mentions_per_day", analytics.mentionsPerDay(safe, days),
                "top_sources", analytics.topSources(safe, days, 8));
    }

    @GetMapping("/politicians/{slug}/headlines")
    public List<Analytics.Headline> headlines(@PathVariable("slug") String slug,
                                              @RequestParam(name = "limit", defaultValue = "12") int limit) {
        return analytics.recentHeadlines(Slug.of(slug), Math.min(limit, 50));
    }
}
