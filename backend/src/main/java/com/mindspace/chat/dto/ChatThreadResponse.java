package com.mindspace.chat.dto;

import java.util.List;

/**
 * The whole visible conversation, plus the user's allowance for today.
 *
 * <p>The allowance is returned with the history rather than only on a rejected
 * send, so the UI can show "3 of 10 messages left today" before somebody types
 * a long message and then gets told no.
 *
 * @param messages          oldest first, decrypted, cleared messages excluded
 * @param messagesUsedToday how many they have sent today
 * @param dailyMessageLimit their plan's allowance, or null for unlimited
 * @param providerName      which model is answering, so a canned mock reply is
 *                          never mistaken for a real one
 */
public record ChatThreadResponse(
        List<ChatMessageResponse> messages,
        int messagesUsedToday,
        Integer dailyMessageLimit,
        String providerName
) {
}
