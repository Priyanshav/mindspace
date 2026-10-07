package com.mindspace.billing;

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
 * What the platform earned from one completed appointment, and what the
 * practitioner is owed.
 *
 * <h2>This table records money. It does not move money.</h2>
 *
 * <p>Automated payouts mean know-your-customer checks, collecting bank details
 * in dozens of countries, handling reversals, and tax reporting. That is a
 * product on its own and a regulated one.
 *
 * <p>So the deliberately simple starting point is: record the split
 * accurately, show practitioners exactly what they are owed, and pay them by
 * bank transfer on a schedule. It scales badly and it is honest, auditable, and
 * shippable. The schema has a {@code status} column so the automated version
 * has somewhere to go later.
 *
 * <p>The database enforces {@code gross = fee + net} with a CHECK constraint.
 * That is cheap and it catches any future change to the fee calculation that
 * forgets to keep the arithmetic honest - which is the kind of bug that is
 * invisible until a practitioner adds up their own invoices.
 */
@Entity
@Table(name = "appointment_payouts")
@Getter
@Setter
@NoArgsConstructor
public class AppointmentPayout {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID appointmentId;

    @Column(nullable = false, updatable = false)
    private UUID psychiatristProfileId;

    /** What the patient paid, in the smallest currency unit. */
    @Column(nullable = false)
    private int grossCents;

    /** The platform's cut. */
    @Column(nullable = false)
    private int platformFeeCents;

    /** What the practitioner is owed. */
    @Column(nullable = false)
    private int netCents;

    @Column(nullable = false, length = 3)
    private String currency = "USD";

    /** PENDING, PAID or CANCELLED. */
    @Column(nullable = false, length = 15)
    private String status = "PENDING";

    private Instant paidAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
