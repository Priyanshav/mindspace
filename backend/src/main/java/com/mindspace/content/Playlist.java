package com.mindspace.content;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * A user's own list of library items.
 *
 * <p>Defaults to PRIVATE, unlike almost everything else in the product. A
 * playlist called "for the bad nights" is a statement about somebody's mental
 * health, and it should not become public because they did not notice a
 * dropdown.
 */
@Entity
@Table(name = "playlists")
@Getter
@Setter
@NoArgsConstructor
public class Playlist {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID ownerUserId;

    @Column(nullable = false, length = 120)
    private String name;

    /** PUBLIC or PRIVATE. Private by default, on purpose. */
    @Column(nullable = false, length = 15)
    private String visibility = "PRIVATE";

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();
}
