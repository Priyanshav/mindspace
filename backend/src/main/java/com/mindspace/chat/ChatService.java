package com.mindspace.chat;

import com.mindspace.billing.PlanGate;
import com.mindspace.common.ai.AiChatMessage;
import com.mindspace.common.ai.AiChatProvider;
import com.mindspace.common.ai.AiUnavailableException;
import com.mindspace.common.audit.AuditActions;
import com.mindspace.common.audit.AuditLogWriter;
import com.mindspace.common.crypto.FieldEncryptionService;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.common.safety.CrisisKeywordDetector;
import com.mindspace.common.safety.CrisisLevel;
import com.mindspace.common.safety.CrisisSignal;
import com.mindspace.common.time.UserClock;
import com.mindspace.chat.dto.ChatMessageResponse;
import com.mindspace.chat.dto.ChatReplyResponse;
import com.mindspace.chat.dto.ChatThreadResponse;
import com.mindspace.chat.dto.SendChatMessageRequest;
import com.mindspace.users.User;
import com.mindspace.users.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The AI support chatbot.
 *
 * <h2>What this class is really doing</h2>
 *
 * <p>Calling a language model is four lines of code. Everything else in this
 * file is the part that makes it safe to point at somebody having a bad night,
 * and it is worth reading in order:
 *
 * <p><b>1. The crisis check runs before the model, not after.</b> If the model
 * is going to answer somebody who mentioned suicide, it is told so in the same
 * request, and the crisis resources are switched on in the response whatever
 * the model says back. We never rely on the model noticing. Models are
 * probabilistic and this is not a place for probability.
 *
 * <p><b>2. The safety event is written before the model is called</b>, in its
 * own transaction. See {@link SafetyEventRecorder} - if the provider then times
 * out, the record of the concerning message survives. Losing it was a real bug
 * waiting to happen.
 *
 * <p><b>3. Messages are encrypted before they are stored.</b> Same treatment as
 * clinical notes. People tell a chatbot things they would not tell a person.
 *
 * <p><b>4. The user is not charged for a message that got no reply.</b> The
 * daily counter goes up after a successful answer, not before. A provider
 * outage that also eats three of somebody's ten free messages would be adding
 * insult to injury.
 *
 * <p><b>5. Clearing the chat hides messages, it does not delete them.</b>
 * Explained in {@link ChatConversation}, and stated in the privacy notice
 * rather than hidden.
 *
 * <h2>What it deliberately does not do</h2>
 *
 * <p>It does not stream. Streaming would be nicer to look at and would double
 * the complexity of every path above - the crisis check, the counter, the
 * encryption and the error handling all become partial. A support chatbot that
 * answers in two seconds without streaming is a fine product.
 *
 * <p>It does not summarise old messages to fit more history in. It sends the
 * most recent {@value #MAX_HISTORY_MESSAGES_SENT} and no more, which is simple
 * to reason about and cheap.
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    /** The counter key used for the daily chatbot allowance. */
    private static final String CHATBOT_DAILY_COUNTER = "chatbot.messages.daily";

    /**
     * How many past messages are sent to the model.
     *
     * <p>Twenty, which is roughly ten exchanges. Enough for the assistant to
     * remember what the conversation is about, and short enough that a
     * months-old thread does not cost a fortune per message or push the model
     * over its context window. When the limit bites, the oldest messages are
     * dropped - the user still sees them, the model just does not.
     */
    private static final int MAX_HISTORY_MESSAGES_SENT = 20;

    private static final String ROLE_USER = "USER";
    private static final String ROLE_ASSISTANT = "ASSISTANT";

    private final ChatConversationRepository chatConversationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final UsageCounterRepository usageCounterRepository;
    private final UserRepository userRepository;
    private final AiChatProvider aiChatProvider;
    private final CrisisKeywordDetector crisisKeywordDetector;
    private final SafetyEventRecorder safetyEventRecorder;
    private final FieldEncryptionService fieldEncryptionService;
    private final PlanGate planGate;
    private final UserClock userClock;
    private final AuditLogWriter auditLogWriter;

    public ChatService(ChatConversationRepository chatConversationRepository,
                       ChatMessageRepository chatMessageRepository,
                       UsageCounterRepository usageCounterRepository,
                       UserRepository userRepository,
                       AiChatProvider aiChatProvider,
                       CrisisKeywordDetector crisisKeywordDetector,
                       SafetyEventRecorder safetyEventRecorder,
                       FieldEncryptionService fieldEncryptionService,
                       PlanGate planGate,
                       UserClock userClock,
                       AuditLogWriter auditLogWriter) {
        this.chatConversationRepository = chatConversationRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.usageCounterRepository = usageCounterRepository;
        this.userRepository = userRepository;
        this.aiChatProvider = aiChatProvider;
        this.crisisKeywordDetector = crisisKeywordDetector;
        this.safetyEventRecorder = safetyEventRecorder;
        this.fieldEncryptionService = fieldEncryptionService;
        this.planGate = planGate;
        this.userClock = userClock;
        this.auditLogWriter = auditLogWriter;
    }

    // -----------------------------------------------------------------------
    // Sending a message
    // -----------------------------------------------------------------------

    /**
     * Sends one message and returns the assistant's reply.
     *
     * <p>The steps are numbered in the body. The order is the point of the
     * method, so please do not reorder them without reading why each one is
     * where it is.
     */
    @Transactional
    public ChatReplyResponse sendMessage(UUID userId, SendChatMessageRequest request) {

        User user = loadUser(userId);
        LocalDate today = userClock.today(user.getTimezone());

        // 1. Is the user allowed another message today?
        //
        // Checked first so that somebody at their limit is told immediately,
        // before we store anything or spend money on a model call.
        int usedToday = messagesUsedToday(userId, today);
        planGate.requireChatbotAllowance(userId, usedToday);

        // 2. Does the message suggest a crisis?
        //
        // Before the model call, so the model can be warned in the same
        // request, and so the safety event is already committed if the model
        // call fails.
        CrisisSignal signal = crisisKeywordDetector.check(request.body());
        if (signal.isConcerning()) {
            safetyEventRecorder.record(userId, "CHATBOT", signal.level());
        }

        // 3. Store the user's message, encrypted.
        ChatConversation conversation = findOrCreateConversation(userId);
        ChatMessage savedUserMessage = saveMessage(conversation.getId(), ROLE_USER, request.body());

        // 4. Ask the model. This is the step that can fail.
        String replyText = askTheModel(
                conversation, savedUserMessage.getId(), request.body(), signal.level());

        // 5. Store the reply and count the message against today's allowance.
        ChatMessage savedReply = saveMessage(conversation.getId(), ROLE_ASSISTANT, replyText);
        usageCounterRepository.incrementBy1(userId, CHATBOT_DAILY_COUNTER, today);

        conversation.setLastMessageAt(Instant.now());
        chatConversationRepository.save(conversation);

        return new ChatReplyResponse(
                toResponse(savedReply, replyText),
                signal.isConcerning(),
                usedToday + 1,
                planGate.chatbotDailyMessageLimit(userId),
                aiChatProvider.providerName());
    }

    /**
     * Builds the request for the model and calls it.
     *
     * <p>Split out from {@link #sendMessage} because the ordering rules in that
     * method are hard enough to follow without the prompt assembly in the
     * middle of them.
     *
     * @param crisisLevel the level from the crisis check on this message
     */
    private String askTheModel(ChatConversation conversation, UUID currentUserMessageId,
                               String newUserMessage, CrisisLevel crisisLevel) {

        List<AiChatMessage> forTheModel = new ArrayList<>();

        forTheModel.add(AiChatMessage.system(ChatPrompts.SYSTEM_PROMPT));

        // The reinforcement is added as a second system message for URGENT
        // only. ELEVATED language - "I can't cope", "falling apart" - shows the
        // support banner but does not need the crisis script; answering "have
        // you thought about calling a helpline?" to somebody describing a hard
        // week would be a strange and unhelpful overreaction.
        if (crisisLevel == CrisisLevel.URGENT) {
            forTheModel.add(AiChatMessage.system(ChatPrompts.CRISIS_REINFORCEMENT));
        }

        // Skip the just-saved user message here because it is appended once below.
        for (ChatMessage past : recentHistory(conversation)) {
            if (currentUserMessageId.equals(past.getId())) {
                continue;
            }
            String body = decryptOrPlaceholder(past);
            if (ROLE_ASSISTANT.equals(past.getRole())) {
                forTheModel.add(AiChatMessage.assistant(body));
            } else {
                forTheModel.add(AiChatMessage.user(body));
            }
        }

        forTheModel.add(AiChatMessage.user(newUserMessage));

        String reply = aiChatProvider.reply(forTheModel);

        if (reply == null || reply.isBlank()) {
            // Treated as an outage rather than saved as an empty message. An
            // empty assistant bubble in the thread looks like the app is
            // broken, and it would be sent back as context forever.
            throw new AiUnavailableException(
                    "The assistant didn't send anything back. Please try again.");
        }

        return reply;
    }

    /**
     * The most recent messages in the thread, oldest first.
     *
     * <p>Fetched in order and then trimmed from the front, rather than fetching
     * in reverse order and flipping the list. Slower on a very long thread and
     * much easier to be sure is correct.
     */
    private List<ChatMessage> recentHistory(ChatConversation conversation) {

        List<ChatMessage> visible = chatMessageRepository
                .findVisible(conversation.getId(), conversation.getClearedAt());

        if (visible.size() <= MAX_HISTORY_MESSAGES_SENT) {
            return visible;
        }
        return visible.subList(visible.size() - MAX_HISTORY_MESSAGES_SENT, visible.size());
    }

    // -----------------------------------------------------------------------
    // Reading and clearing the thread
    // -----------------------------------------------------------------------

    /**
     * The user's own conversation.
     *
     * <p>Takes no conversation id and no user id from the caller. There is one
     * thread per person and it is always the caller's own, which removes the
     * whole class of bug where someone reads another user's chat by changing an
     * id in the URL.
     */
    @Transactional(readOnly = true)
    public ChatThreadResponse threadFor(UUID userId) {

        User user = loadUser(userId);
        LocalDate today = userClock.today(user.getTimezone());

        Optional<ChatConversation> conversation = mostRecentConversation(userId);

        List<ChatMessageResponse> messages = conversation
                .map(this::visibleMessagesAsResponses)
                .orElseGet(List::of);

        return new ChatThreadResponse(
                messages,
                messagesUsedToday(userId, today),
                planGate.chatbotDailyMessageLimit(userId),
                aiChatProvider.providerName());
    }

    /**
     * Hides everything in the thread so far.
     *
     * <p>Sets a timestamp instead of deleting rows. Two reasons, and the second
     * one is the honest one:
     *
     * <ol>
     *   <li>A conversation that raised a crisis flag must not be erasable by
     *       the person who raised it, or the safety queue can be emptied by the
     *       user it exists to protect.</li>
     *   <li>Deletion of health data is a right, not a button. The real deletion
     *       path is "delete my account", which removes the conversation rows
     *       with it. "Clear chat" is a tidiness feature, and calling it
     *       anything else would be a lie.</li>
     * </ol>
     *
     * <p>Which is exactly what the privacy notice says: clearing hides the
     * thread from you and from the assistant, and deleting your account removes
     * it.
     */
    @Transactional
    public void clearThread(UUID userId) {

        Optional<ChatConversation> existing = mostRecentConversation(userId);
        if (existing.isEmpty()) {
            return; // Nothing to clear. Not an error.
        }

        ChatConversation conversation = existing.get();
        conversation.setClearedAt(Instant.now());
        chatConversationRepository.save(conversation);

        auditLogWriter.record(userId, AuditActions.CHAT_THREAD_CLEARED,
                "CHAT_CONVERSATION", conversation.getId());
    }

    // -----------------------------------------------------------------------
    // Small helpers
    // -----------------------------------------------------------------------

    /** How many chatbot messages the user has sent on their own today. */
    private int messagesUsedToday(UUID userId, LocalDate today) {
        return usageCounterRepository.findFor(userId, CHATBOT_DAILY_COUNTER, today)
                .map(UsageCounter::getCount)
                .orElse(0);
    }

    /**
     * The user's thread, creating it on first use.
     *
     * <p>One conversation per user. A list of separate threads is a nice
     * feature and is not this feature - it would need naming, switching and
     * deleting, all for a support assistant most people use in short bursts.
     */
    private ChatConversation findOrCreateConversation(UUID userId) {

        Optional<ChatConversation> existing = mostRecentConversation(userId);
        if (existing.isPresent()) {
            return existing.get();
        }

        ChatConversation conversation = new ChatConversation();
        conversation.setUserId(userId);
        return chatConversationRepository.save(conversation);
    }

    private Optional<ChatConversation> mostRecentConversation(UUID userId) {
        List<ChatConversation> all = chatConversationRepository
                .findByUserIdOrderByStartedAtDesc(userId);
        return all.isEmpty() ? Optional.empty() : Optional.of(all.get(0));
    }

    /** Encrypts and stores one message. */
    private ChatMessage saveMessage(UUID conversationId, String role, String body) {

        ChatMessage message = new ChatMessage();
        message.setConversationId(conversationId);
        message.setRole(role);
        message.setBodyEncrypted(fieldEncryptionService.encrypt(body));

        // A rough token estimate, used only for the usage screen. Four
        // characters per token is the usual rule of thumb for English. It is
        // an estimate and is labelled as one everywhere it is shown; billing
        // does not depend on it.
        message.setTokenCount(Math.max(1, body.length() / 4));

        return chatMessageRepository.save(message);
    }

    private List<ChatMessageResponse> visibleMessagesAsResponses(ChatConversation conversation) {

        List<ChatMessage> visible = chatMessageRepository
                .findVisible(conversation.getId(), conversation.getClearedAt());

        List<ChatMessageResponse> responses = new ArrayList<>();
        for (ChatMessage message : visible) {
            responses.add(toResponse(message, decryptOrPlaceholder(message)));
        }
        return responses;
    }

    private ChatMessageResponse toResponse(ChatMessage message, String plainBody) {
        return new ChatMessageResponse(
                message.getId(), message.getRole(), plainBody, message.getCreatedAt());
    }

    /**
     * Decrypts a stored message, or returns a placeholder if it will not
     * decrypt.
     *
     * <p>This should never happen, and if it does the cause is an encryption
     * key that changed - the one operational mistake that makes old data
     * unreadable. Returning a placeholder for the affected message means the
     * rest of the conversation still loads. Throwing would make the whole chat
     * screen a 500, which turns one lost message into a completely broken
     * feature.
     *
     * <p>Logged at ERROR without the ciphertext, because somebody needs to know
     * the key situation is wrong.
     */
    private String decryptOrPlaceholder(ChatMessage message) {
        try {
            return fieldEncryptionService.decrypt(message.getBodyEncrypted());
        } catch (Exception ex) {
            log.error("Could not decrypt chat message {} - has the field encryption key changed?",
                    message.getId());
            return "[This message could not be read.]";
        }
    }

    private User loadUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("We couldn't find your account."));
    }
}
