package com.mindspace.billing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    List<Invoice> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<Invoice> findByProviderInvoiceId(String providerInvoiceId);

    /** Used by the admin revenue figure. */
    List<Invoice> findByStatus(String status);
}
