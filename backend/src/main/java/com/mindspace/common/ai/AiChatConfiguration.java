package com.mindspace.common.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chooses which AI provider is live, based on whether a key is configured.
 *
 * <p><b>The rule: no key means the mock.</b> Not an error at startup, and not a
 * real provider with an empty key that fails on the first message. A developer
 * who has just cloned the repository gets a working chatbot screen immediately,
 * and the log says plainly which provider is in use so nobody is confused about
 * why the replies are canned.
 *
 * <p>The default base URL points at Groq, which has a free tier and speaks the
 * OpenAI API shape. Nothing in the code depends on that choice - see
 * {@link AiChatProvider}.
 */
@Configuration
public class AiChatConfiguration {

    private static final Logger log = LoggerFactory.getLogger(AiChatConfiguration.class);

    @Bean
    public AiChatProvider aiChatProvider(
            ObjectMapper objectMapper,
            @Value("${mindspace.ai.base-url:https://api.groq.com/openai/v1}") String baseUrl,
            @Value("${mindspace.ai.api-key:}") String apiKey,
            @Value("${mindspace.ai.model:llama-3.3-70b-versatile}") String model) {

        if (apiKey == null || apiKey.isBlank()) {
            log.warn("No AI API key configured (mindspace.ai.api-key). "
                    + "Using the offline mock chatbot. Replies will be canned.");
            return new MockAiChatProvider();
        }

        log.info("AI chatbot using OpenAI-compatible provider at {} with model {}", baseUrl, model);
        return new OpenAiCompatibleChatProvider(objectMapper, baseUrl, apiKey, model);
    }
}
