package com.mindspace.common.ai;

import java.util.List;

/**
 * How the chatbot gets its replies.
 *
 * <p>An interface because the model behind this will change, and because the
 * default for local development must not be a paid API call. There are two
 * implementations: {@link MockAiChatProvider}, which needs no network and no
 * key, and {@link OpenAiCompatibleChatProvider}, which talks to anything
 * speaking the OpenAI chat-completions shape - Groq's free tier, OpenAI,
 * Together, or a local Ollama.
 *
 * <p>Which one is active is decided by configuration, not by code. See
 * {@code AiChatConfiguration}.
 */
public interface AiChatProvider {

    /**
     * Asks for the next reply.
     *
     * @param conversation the messages so far, oldest first, system prompt included
     * @return the assistant's reply text
     */
    String reply(List<AiChatMessage> conversation);

    /** Shown in the admin panel so it is obvious which provider is live. */
    String providerName();
}
