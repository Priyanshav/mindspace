package com.mindspace.billing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

    /**
     * The user's live subscription, if they have one.
     *
     * <p>The status list matches {@link Subscription#LIVE_STATUSES} and the
     * partial unique index in migration V18, so at most one row can come back.
     */
    @Query("""
           SELECT s FROM Subscription s
            WHERE s.userId = :userId
              AND s.status IN ('TRIALING', 'ACTIVE', 'PAST_DUE')
           """)
    Optional<Subscription> findLiveForUser(@Param("userId") UUID userId);

    Optional<Subscription> findByProviderSubscriptionId(String providerSubscriptionId);

    List<Subscription> findByUserIdOrderByCreatedAtDesc(UUID userId);

    long countByStatus(String status);
}
