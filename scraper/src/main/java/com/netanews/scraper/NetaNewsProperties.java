package com.netanews.scraper;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Scraper settings. The politician list lives in politicians.yaml at the repo
 * root (imported via spring.config.import) so it can be edited without
 * touching service config.
 */
@ConfigurationProperties(prefix = "netanews")
public record NetaNewsProperties(List<String> politicians) {
}
