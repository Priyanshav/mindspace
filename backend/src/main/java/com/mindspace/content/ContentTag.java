package com.mindspace.content;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.util.UUID;

/**
 * One tag on one library item, such as "sleep" or "anxiety".
 *
 * <p>A join table with the tag as text rather than a tags table with ids.
 * With a few dozen tags, the id table buys a join on every read and saves
 * nothing worth having. If tags ever need descriptions, colours or synonyms,
 * that is the point to normalise them.
 */
@Entity
@Table(name = "content_tags")
@Getter
@Setter
@NoArgsConstructor
public class ContentTag {

    @EmbeddedId
    private ContentTagId id;

    public ContentTag(UUID contentItemId, String tag) {
        this.id = new ContentTagId(contentItemId, tag);
    }

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class ContentTagId implements Serializable {

        @Column(name = "content_item_id", nullable = false)
        private UUID contentItemId;

        @Column(name = "tag", nullable = false, length = 40)
        private String tag;
    }
}
