package com.mindspace.common.ai;

import java.util.List;

/**
 * A chatbot that needs no API key and no network.
 *
 * <p>This is the default when no AI provider is configured, which means the
 * default for a fresh checkout. That matters for three reasons: a new developer
 * can run the whole product without signing up for anything, the test suite
 * never depends on a third party being up, and nobody accidentally spends money
 * running the app locally.
 *
 * <p>It does not pretend to be intelligent. It reflects back what it was told
 * and points at the real resources, which is honest about what it is and still
 * exercises every code path around it: the conversation store, the encryption,
 * the usage counter, and the crisis check.
 */
public class MockAiChatProvider implements AiChatProvider {

    @Override
    public String reply(List<AiChatMessage> conversation) {

        String lastUserMessage = "";
        for (AiChatMessage message : conversation) {
            if ("user".equals(message.role())) {
                lastUserMessage = message.body();
            }
        }

        String preview = lastUserMessage.length() > 120
                ? lastUserMessage.substring(0, 120) + "..."
                : lastUserMessage;

        return """
               Thanks for telling me that. Here's what I heard:

               "%s"

               I'm the offline stand-in for MindSpace's assistant, so I can't \
               give a real response - but the rest of the app works normally. \
               Set MINDSPACE_AI_API_KEY to connect a real model.

               If you'd like to talk to a person, the Support page lists crisis \
               lines that are open right now, and you can book a session from \
               the Practitioners page."""
                .formatted(preview);
    }

    @Override
    public String providerName() {
        return "Mock (offline, no API key configured)";
    }
}
