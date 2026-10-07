package com.mindspace.billing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BillingEventRepository extends JpaRepository<BillingEvent, UUID> {

    Optional<BillingEvent> findByProviderAndProviderEventId(String provider, String providerEventId);

    /** Deliveries that failed, for the admin screen and for replay. */
    List<BillingEvent> findByProcessedAtIsNullOrderByReceivedAtAsc();
}
