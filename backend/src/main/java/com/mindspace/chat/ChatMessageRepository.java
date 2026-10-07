package com.mindspace.chat;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {

    /** Every message in a conversation, oldest first. */
    List<ChatMessage> findByConversationIdOrderByCreatedAtAsc(UUID conversationId);

    /** Only the messages written after the thread was cleared, oldest first. */
    List<ChatMessage> findByConversationIdAndCreatedAtAfterOrderByCreatedAtAsc(
            UUID conversationId, Instant clearedAt);

    /**
     * The visible messages in a conversation, oldest first.
     *
     * <h2>Why this is two queries and an if, not one clever query</h2>
     *
     * <p>The obvious version was one JPQL query handling both cases:
     *
     * <pre>
     *   WHERE m.conversationId = :conversationId
     *     AND (:clearedAt IS NULL OR m.createdAt &gt; :clearedAt)
     * </pre>
     *
     * <p>That reads nicely and it does not work. When {@code clearedAt} is
     * null, Hibernate sends an untyped parameter and Postgres answers
     * {@code ERROR: could not determine data type of parameter $2}. It cannot
     * infer a type for a parameter whose only unambiguous use is
     * {@code ? IS NULL}, so every chatbot message failed with a 500 until the
     * user had cleared their thread at least once.
     *
     * <p>Worth knowing <b>why the same pattern works elsewhere</b> in this
     * codebase, in {@code ExerciseRepository} and
     * {@code ContentItemRepository}: those parameters are strings, and Postgres
     * falls back to {@code text} for an untyped parameter, which is compatible
     * with the column. There is no such fallback for a timestamp. So the
     * pattern is not simply wrong - it is wrong in a way that depends on the
     * column type, which is exactly the kind of trap that survives review.
     *
     * <p>Two derived queries and a null check are longer, need no JPQL at all,
     * and are obviously correct for both cases.
     *
     * @param clearedAt when the user last cleared the thread, or null if never
     */
    default List<ChatMessage> findVisible(UUID conversationId, Instant clearedAt) {

        if (clearedAt == null) {
            return findByConversationIdOrderByCreatedAtAsc(conversationId);
        }
        return findByConversationIdAndCreatedAtAfterOrderByCreatedAtAsc(conversationId, clearedAt);
    }
}
