package com.netanews.processor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.netanews.common.storage.LocalFsStorage;
import com.netanews.common.storage.S3Storage;
import com.netanews.common.storage.Storage;
import software.amazon.awssdk.services.s3.S3Client;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.nio.file.Path;

/**
 * Profile-selected Storage backend. The aws-profile S3 implementation is added
 * in the AWS step; until then the app fails fast if started with --spring.profiles.active=aws.
 */
@Configuration
public class StorageConfig {

    @Bean
    @Profile("!aws")
    Storage localStorage(@Value("${netanews.storage.root:data}") String root) {
        return new LocalFsStorage(Path.of(root));
    }

    @Bean
    @Profile("aws")
    Storage s3Storage(@Value("${netanews.storage.bucket}") String bucket) {
        return new S3Storage(S3Client.create(), bucket);
    }

    @Bean
    ObjectMapper objectMapper() {
        return new ObjectMapper().registerModule(new JavaTimeModule());
    }
}
