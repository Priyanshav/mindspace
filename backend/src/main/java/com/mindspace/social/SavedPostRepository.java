package com.mindspace.social;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface SavedPostRepository extends JpaRepository<SavedPost, SavedPost.SavedPostId> {

    /** Same batched approach as likes, for the same N+1 reason. */
    @Query("""
           SELECT s.id.postId FROM SavedPost s
            WHERE s.id.userId = :userId AND s.id.postId IN :postIds
           """)
    List<UUID> findSavedPostIds(@Param("userId") UUID userId,
                                @Param("postIds") Collection<UUID> postIds);
}
