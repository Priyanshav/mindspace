package com.mindspace.content;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PlaylistRepository extends JpaRepository<Playlist, UUID> {

    List<Playlist> findByOwnerUserIdOrderByCreatedAtDesc(UUID ownerUserId);

    long countByOwnerUserId(UUID ownerUserId);
}
