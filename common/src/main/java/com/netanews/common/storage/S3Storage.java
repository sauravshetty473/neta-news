package com.netanews.common.storage;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * S3-backed {@link Storage} for the aws profile. Same key layout as
 * {@link LocalFsStorage} under a bucket, so Athena's external table
 * (sql/athena_setup.sql) reads it directly.
 *
 * Note: S3 has no append, so appendLines is read-modify-write. Fine at this
 * pipeline's scale (one small object per politician per day, one writer).
 */
public class S3Storage implements Storage {

    private final S3Client s3;
    private final String bucket;

    public S3Storage(S3Client s3, String bucket) {
        this.s3 = s3;
        this.bucket = bucket;
    }

    @Override
    public synchronized void appendLines(String path, List<String> lines) {
        String appended = lines.stream().map(l -> l + "\n").collect(Collectors.joining());
        String content = getString(path).map(existing -> existing + appended).orElse(appended);
        putString(path, content);
    }

    @Override
    public void putString(String path, String content) {
        s3.putObject(b -> b.bucket(bucket).key(path).contentType("application/json"),
                RequestBody.fromString(content, StandardCharsets.UTF_8));
    }

    @Override
    public Optional<String> getString(String path) {
        try {
            return Optional.of(s3.getObjectAsBytes(b -> b.bucket(bucket).key(path))
                    .asString(StandardCharsets.UTF_8));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        }
    }

    @Override
    public List<String> list(String prefix) {
        return s3.listObjectsV2Paginator(b -> b.bucket(bucket).prefix(prefix))
                .contents().stream()
                .map(o -> o.key())
                .sorted()
                .toList();
    }
}
