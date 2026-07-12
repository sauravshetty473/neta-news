package com.netanews.dashboard;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/** Tracked politicians, imported from politicians.yaml at the repo root. */
@ConfigurationProperties(prefix = "netanews")
public record PoliticiansProperties(List<String> politicians) {
}
