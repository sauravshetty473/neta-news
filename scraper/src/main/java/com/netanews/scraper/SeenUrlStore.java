package com.netanews.scraper;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dedupe store: a plain text file with one already-published article URL per
 * line. Loaded into memory at startup; appended on every new URL.
 */
@Component
public class SeenUrlStore {

    private static final Logger log = LoggerFactory.getLogger(SeenUrlStore.class);

    private final Path file;
    private final Set<String> seen = ConcurrentHashMap.newKeySet();

    public SeenUrlStore(@Value("${netanews.seen-urls-file:data/seen-urls.txt}") String file) {
        this.file = Path.of(file);
    }

    @PostConstruct
    void load() throws IOException {
        if (Files.exists(file)) {
            seen.addAll(Files.readAllLines(file));
            log.info("Loaded {} seen URLs from {}", seen.size(), file);
        } else {
            Files.createDirectories(file.toAbsolutePath().getParent());
        }
    }

    /** Returns true if the URL was not seen before (and marks it seen). */
    public synchronized boolean markNew(String url) {
        if (!seen.add(url)) {
            return false;
        }
        try {
            Files.writeString(file, url + System.lineSeparator(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to persist seen URL", e);
        }
        return true;
    }
}
