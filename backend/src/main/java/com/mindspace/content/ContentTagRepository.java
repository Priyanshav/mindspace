package com.mindspace.content;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ContentTagRepository extends JpaRepository<ContentTag, ContentTag.ContentTagId> {

    /**
     * Every tag for a batch of items, in one query.
     *
     * <p>Batched because the library page shows twenty items with their tags,
     * and asking per item is twenty extra queries - the N+1 pattern that makes
     * a list page slow for no visible reason.
     */
    @Query("SELECT t FROM ContentTag t WHERE t.id.contentItemId IN :contentItemIds")
    List<ContentTag> findForItems(@Param("contentItemIds") Collection<UUID> contentItemIds);

    /** The distinct tags in use, for the filter chips. */
    @Query("SELECT DISTINCT t.id.tag FROM ContentTag t ORDER BY t.id.tag")
    List<String> findDistinctTags();

    void deleteByIdContentItemId(UUID contentItemId);
}
