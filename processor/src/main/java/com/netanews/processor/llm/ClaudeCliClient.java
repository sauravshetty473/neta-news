package com.netanews.processor.llm;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Local-profile LLM client: shells out to the Claude Code CLI in headless mode
 * ({@code claude -p}). Uses the developer's Claude subscription — zero API cost.
 */
@Component
@Profile("!aws")
public class ClaudeCliClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(ClaudeCliClient.class);

    private final String binary;
    private final String model;
    private final int timeoutSeconds;

    public ClaudeCliClient(@Value("${netanews.llm.claude-binary:claude}") String binary,
                           @Value("${netanews.llm.claude-model:haiku}") String model,
                           @Value("${netanews.llm.timeout-seconds:180}") int timeoutSeconds) {
        this.binary = binary;
        this.model = model;
        this.timeoutSeconds = timeoutSeconds;
    }

    @Override
    public String complete(String prompt) {
        try {
            Process process = new ProcessBuilder(binary, "-p", prompt, "--model", model)
                    .redirectErrorStream(false)
                    .start();
            String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IllegalStateException("claude CLI timed out after " + timeoutSeconds + "s");
            }
            if (process.exitValue() != 0) {
                throw new IllegalStateException("claude CLI exited " + process.exitValue() + ": " + stderr.strip());
            }
            return stdout.strip();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to run claude CLI (" + binary + ")", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted waiting for claude CLI", e);
        }
    }
}
