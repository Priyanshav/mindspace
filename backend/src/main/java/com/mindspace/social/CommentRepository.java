package com.mindspace.social;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CommentRepository extends JpaRepository<Comment, UUID> {

    /** A post's comments, oldest first, so a conversation reads top to bottom. */
    List<Comment> findByPostIdAndDeletedAtIsNullOrderByCreatedAtAsc(UUID postId);

    long countByPostIdAndDeletedAtIsNull(UUID postId);
}
