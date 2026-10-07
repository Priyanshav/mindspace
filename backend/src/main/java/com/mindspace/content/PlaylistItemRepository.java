package com.mindspace.content;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PlaylistItemRepository
        extends JpaRepository<PlaylistItem, PlaylistItem.PlaylistItemId> {

    List<PlaylistItem> findByIdPlaylistIdOrderByPositionAsc(UUID playlistId);

    long countByIdPlaylistId(UUID playlistId);

    void deleteByIdPlaylistId(UUID playlistId);
}
