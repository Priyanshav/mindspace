package com.mindspace.psychiatrists;

/**
 * Where a practitioner's application has got to.
 *
 * <p>Only {@link #APPROVED} may take bookings. Everything else is treated as
 * "not a practitioner yet" by the booking and notes code, so a half-reviewed
 * application can never see a patient.
 */
public enum VerificationStatus {

    /** Submitted and waiting for a human to check the documents. */
    PENDING,

    /** Checked and cleared. This is the only status that can see patients. */
    APPROVED,

    /** Refused. {@code rejectionReason} is required, so we can tell them why. */
    REJECTED,

    /** The applicant pulled out, or an approved practitioner left. */
    WITHDRAWN
}
