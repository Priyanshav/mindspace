package com.mindspace.social;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PostMediaRepository extends JpaRepository<PostMedia, PostMedia.PostMediaId> {

    /**
     * Media for a whole page of posts in one query.
     *
     * <p>Returns rows rather than a map because Spring Data cannot build a map;
     * the service groups them. Doing this per post would be one query per post
     * on every feed page.
     */
    @Query("""
           SELECT m FROM PostMedia m
            WHERE m.id.postId IN :postIds
            ORDER BY m.id.postId, m.position
           """)
    List<PostMedia> findForPosts(@Param("postIds") Collection<UUID> postIds);

    List<PostMedia> findByIdPostIdOrderByPositionAsc(UUID postId);
}
