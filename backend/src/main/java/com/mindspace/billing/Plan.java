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
 * A subscription plan.
 *
 * <p><b>{@code features} is a jsonb column, and that is a considered choice.</b>
 * Plan limits change often - a marketing decision, not a schema change - and
 * every new limit as a column would mean a migration and a deploy to change a
 * number. As JSON, "raise the Free chatbot allowance to 15" is one UPDATE.
 *
 * <p>The cost is that nothing checks the shape of it. That is contained by
 * reading it in exactly one place, {@link PlanFeatures}, which handles a missing
 * or malformed key by falling back to the safe default rather than throwing.
 *
 * <p>Prices are integers in the smallest currency unit. Never floating point:
 * money arithmetic in binary floating point accumulates error, and a plan price
 * that is a cent out is a support ticket every month forever.
 */
@Entity
@Table(name = "plans")
@Getter
@Setter
@NoArgsConstructor
public class Plan {

    @Id
    @GeneratedValue
    private UUID id;

    /** FREE, PREMIUM or PSYCHIATRIST_LISTED. */
    @Column(nullable = false, length = 30)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    private String description;

    @Column(nullable = false)
    private int priceCents = 0;

    @Column(nullable = false, length = 3)
    private String currency = "USD";

    /** MONTH, YEAR or NONE. NONE is the free plan, which never renews. */
    @Column(nullable = false, length = 10)
    private String billingInterval = "MONTH";

    /** The Stripe price id. Null until the plan is wired up in Stripe. */
    @Column(length = 120)
    private String providerPriceId;

    /**
     * JSON string of limits and flags. Read through {@link PlanFeatures}.
     *
     * <p>{@code @JdbcTypeCode(SqlTypes.JSON)} rather than a plain String
     * column. The database column is {@code jsonb}, and without this Hibernate
     * both fails schema validation at startup and, if that were skipped, binds
     * the value as {@code varchar} - which Postgres refuses for a jsonb column.
     * The same annotation is used on audit_logs.metadata and
     * user_settings for the same reason.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String features = "{}";

    @Column(nullable = false)
    private boolean isActive = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
