package com.netanews.processor.llm;

/**
 * Text-in/text-out LLM abstraction.
 * Local profile: Claude Code CLI ({@code claude -p}, covered by the Claude
 * subscription). AWS profile: Bedrock (Claude Haiku).
 */
public interface LlmClient {

    /** Sends the prompt and returns the model's text response. */
    String complete(String prompt);
}
