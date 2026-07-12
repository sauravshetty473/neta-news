package com.netanews.processor.llm;

import com.anthropic.bedrock.backends.BedrockMantleBackend;
import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

/**
 * AWS-profile LLM client: Claude on Amazon Bedrock via the official Anthropic
 * Java SDK (Mantle backend). Credentials/region come from the standard AWS
 * environment (AWS_REGION + credential provider chain).
 */
@Component
@Profile("aws")
public class BedrockLlmClient implements LlmClient {

    private final AnthropicClient client;
    private final String model;

    public BedrockLlmClient(@Value("${netanews.llm.bedrock-model:anthropic.claude-haiku-4-5}") String model) {
        this.client = AnthropicOkHttpClient.builder()
                .backend(BedrockMantleBackend.fromEnv())
                .build();
        this.model = model;
    }

    @Override
    public String complete(String prompt) {
        MessageCreateParams params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(1024L)
                .addUserMessage(prompt)
                .build();
        Message response = client.messages().create(params);
        return response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(text -> text.text())
                .collect(Collectors.joining())
                .strip();
    }
}
