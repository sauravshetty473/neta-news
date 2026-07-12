package com.netanews.common.storage;

import java.util.List;
import java.util.Optional;

/**
 * Minimal object-store abstraction. Paths are '/'-separated keys relative to
 * the store root (e.g. "raw/politician=narendra-modi/dt=2026-07-12/articles.jsonl").
 *
 * Implementations: {@link LocalFsStorage} (local profile), S3Storage (aws profile).
 */
public interface Storage {

    /** Appends the given lines (plus trailing newlines) to the object, creating it if absent. */
    void appendLines(String path, List<String> lines);

    /** Creates or replaces the object with the given content. */
    void putString(String path, String content);

    /** Reads the whole object as a UTF-8 string, if it exists. */
    Optional<String> getString(String path);

    /** Lists object keys under the given prefix (recursive). */
    List<String> list(String prefix);
}
