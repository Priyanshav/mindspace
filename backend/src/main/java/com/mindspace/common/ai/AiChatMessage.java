package com.mindspace.common.ai;

/**
 * One turn of a conversation, as the AI provider sees it.
 *
 * @param role SYSTEM, USER or ASSISTANT
 * @param body the text
 */
public record AiChatMessage(String role, String body) {

    public static AiChatMessage system(String body) {
        return new AiChatMessage("system", body);
    }

    public static AiChatMessage user(String body) {
        return new AiChatMessage("user", body);
    }

    public static AiChatMessage assistant(String body) {
        return new AiChatMessage("assistant", body);
    }
}
