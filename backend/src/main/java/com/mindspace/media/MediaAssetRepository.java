package com.mindspace.media;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MediaAssetRepository extends JpaRepository<MediaAsset, UUID> {

    List<MediaAsset> findByOwnerUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID ownerUserId);

    /**
     * Finds a previous upload of the same bytes by the same person.
     *
     * <p>Used to avoid storing the same 40 MB video twice when somebody
     * re-uploads after a flaky connection. Scoped to the owner on purpose:
     * matching across users would let one person learn that another had
     * uploaded a particular file, which is a real privacy leak dressed up as
     * an optimisation.
     */
    Optional<MediaAsset> findByOwnerUserIdAndChecksumAndDeletedAtIsNull(
            UUID ownerUserId, String checksum);

    long countByOwnerUserIdAndKindAndDeletedAtIsNull(UUID ownerUserId, String kind);
}
