package com.mindspace.chat;

import com.mindspace.chat.dto.ChatReplyResponse;
import com.mindspace.chat.dto.ChatThreadResponse;
import com.mindspace.chat.dto.SendChatMessageRequest;
import com.mindspace.security.AuthenticatedUser;
import com.mindspace.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The chatbot endpoints.
 *
 * <p>Three of them, and none takes an id. The thread is always the caller's
 * own, identified from the verified access token, so there is no parameter an
 * attacker could change to read somebody else's conversation.
 *
 * <p>Guests get nothing here. The chatbot needs an account because it needs a
 * plan to meter against, and because an anonymous mental health chatbot with no
 * way to follow up a crisis signal would be irresponsible.
 */
@RestController
@RequestMapping("/api/chat")
@Tag(name = "AI support chatbot")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @GetMapping("/thread")
    @PreAuthorize("hasAuthority('" + Permissions.CHATBOT_MESSAGE + "')")
    @Operation(summary = "The signed-in user's conversation",
            description = "Returns the visible messages oldest first, plus how many messages "
                    + "have been used today and the plan's daily allowance.")
    public ResponseEntity<ChatThreadResponse> thread(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(chatService.threadFor(caller.id()));
    }

    /**
     * Sends a message and waits for the reply.
     *
     * <p>Returns 200 rather than 201. The interesting thing in the response is
     * the assistant's answer, not the fact that a row was created, and there is
     * no URL a client could usefully fetch a single chat message from.
     *
     * <p>Possible failures the frontend must handle: 409 PLAN_LIMIT_REACHED
     * when the daily allowance is used up, and 503 AI_UNAVAILABLE when the
     * provider is down or slow. Both are shown as normal messages in the
     * thread, not as error toasts, because a red banner is a poor thing to
     * show somebody mid-conversation.
     */
    @PostMapping("/messages")
    @PreAuthorize("hasAuthority('" + Permissions.CHATBOT_MESSAGE + "')")
    @Operation(summary = "Send a message to the assistant",
            description = "Returns the reply. crisisSupportShown is true when the message "
                    + "triggered the safety check, and the UI must then pin the crisis "
                    + "resources panel open.")
    public ResponseEntity<ChatReplyResponse> send(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody SendChatMessageRequest request) {

        return ResponseEntity.ok(chatService.sendMessage(caller.id(), request));
    }

    /**
     * Clears the thread.
     *
     * <p>Named "clear" in the API as well as in the UI, and documented as
     * hiding rather than deleting, so nobody integrating with this endpoint
     * believes it erases the messages. See {@link ChatService#clearThread}.
     */
    @DeleteMapping("/thread")
    @PreAuthorize("hasAuthority('" + Permissions.CHATBOT_MESSAGE + "')")
    @Operation(summary = "Clear the conversation",
            description = "Hides every message so far from the user and from the assistant. "
                    + "Messages are retained for safety review and are removed when the "
                    + "account is deleted; this is stated in the privacy notice.")
    public ResponseEntity<Void> clear(@AuthenticationPrincipal AuthenticatedUser caller) {

        chatService.clearThread(caller.id());
        return ResponseEntity.noContent().build();
    }
}
