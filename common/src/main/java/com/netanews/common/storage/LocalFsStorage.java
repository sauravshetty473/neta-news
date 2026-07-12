package com.netanews.common.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Filesystem-backed {@link Storage} used by the local profile. Mirrors the S3
 * key layout under a root directory (default: ./data) so switching to S3 is
 * purely a config change.
 */
public class LocalFsStorage implements Storage {

    private final Path root;

    public LocalFsStorage(Path root) {
        this.root = root;
    }

    private Path resolve(String path) {
        Path resolved = root.resolve(path).normalize();
        if (!resolved.startsWith(root.toAbsolutePath().normalize()) && !resolved.startsWith(root.normalize())) {
            throw new IllegalArgumentException("Path escapes storage root: " + path);
        }
        return resolved;
    }

    @Override
    public synchronized void appendLines(String path, List<String> lines) {
        Path file = resolve(path);
        try {
            Files.createDirectories(file.getParent());
            Files.write(file,
                    lines.stream().map(l -> l + "\n").collect(StringBuilder::new, StringBuilder::append, StringBuilder::append).toString().getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed appending to " + file, e);
        }
    }

    @Override
    public synchronized void putString(String path, String content) {
        Path file = resolve(path);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed writing " + file, e);
        }
    }

    @Override
    public Optional<String> getString(String path) {
        Path file = resolve(path);
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed reading " + file, e);
        }
    }

    @Override
    public List<String> list(String prefix) {
        Path dir = resolve(prefix);
        if (!Files.exists(dir)) {
            return List.of();
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(Files::isRegularFile)
                    .map(p -> root.relativize(p).toString().replace('\\', '/'))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed listing " + dir, e);
        }
    }
}
