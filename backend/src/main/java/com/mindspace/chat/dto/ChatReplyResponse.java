package com.mindspace.chat.dto;

/**
 * The assistant's answer, plus everything the UI needs to react to it.
 *
 * @param reply              the assistant's message
 * @param crisisSupportShown true when the user's message suggested crisis, so
 *                           the UI pins the crisis resources panel open rather
 *                           than leaving it to be noticed
 * @param messagesUsedToday  how many messages they have sent today
 * @param dailyMessageLimit  their plan's allowance, or null for unlimited
 * @param providerName       which model answered, shown in developer mode so a
 *                           canned mock reply is never mistaken for a real one
 */
public record ChatReplyResponse(
        ChatMessageResponse reply,
        boolean crisisSupportShown,
        int messagesUsedToday,
        Integer dailyMessageLimit,
        String providerName
) {
}
