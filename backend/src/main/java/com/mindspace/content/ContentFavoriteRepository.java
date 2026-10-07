package com.mindspace.content;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ContentFavoriteRepository
        extends JpaRepository<ContentFavorite, ContentFavorite.ContentFavoriteId> {

    List<ContentFavorite> findByIdUserIdOrderByCreatedAtDesc(UUID userId);

    /** Which of these items the viewer has favourited, in one query. */
    @Query("""
           SELECT f.id.contentItemId FROM ContentFavorite f
            WHERE f.id.userId = :userId
              AND f.id.contentItemId IN :contentItemIds
           """)
    List<UUID> findFavouritedIdsAmong(@Param("userId") UUID userId,
                                      @Param("contentItemIds") Collection<UUID> contentItemIds);

    long countByIdContentItemId(UUID contentItemId);
}
