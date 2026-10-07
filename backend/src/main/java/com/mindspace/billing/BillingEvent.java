package com.mindspace.billing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * One webhook delivery from the payment provider, stored before it is acted on.
 *
 * <h2>Why the raw event is written down first</h2>
 *
 * <p>{@code providerEventId} is unique, and that single constraint is what
 * makes webhook handling safe. Payment providers retry deliveries - on a
 * timeout, on a 500, sometimes just because - and will happily send the same
 * event several times. Inserting here first means a duplicate hits the unique
 * index and is skipped, so one payment cannot grant two months of Premium.
 *
 * <p>The full payload is kept because when a subscription is in the wrong
 * state, the only way to find out what actually happened is to read what the
 * provider actually said. Reconstructing it from our own tables tells you what
 * we believed, which is the thing in question.
 *
 * <p>{@code processingError} rather than a crash. A webhook we cannot process
 * is recorded with the reason and can be replayed after a fix, instead of being
 * lost in a 500 that the provider eventually gives up retrying.
 */
@Entity
@Table(name = "billing_events")
@Getter
@Setter
@NoArgsConstructor
public class BillingEvent {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, length = 20)
    private String provider = "STRIPE";

    @Column(nullable = false, updatable = false, length = 120)
    private String providerEventId;

    @Column(nullable = false, length = 80)
    private String eventType;

    /** The provider's own JSON, exactly as delivered. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String payload;

    @Column(nullable = false, updatable = false)
    private Instant receivedAt = Instant.now();

    private Instant processedAt;

    private String processingError;
}
