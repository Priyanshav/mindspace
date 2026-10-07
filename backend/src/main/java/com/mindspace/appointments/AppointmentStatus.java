package com.mindspace.appointments;

import java.util.Set;

/**
 * The life of a booking.
 *
 * <p>REQUESTED to CONFIRMED to COMPLETED is the happy path. The practitioner
 * confirms rather than the slot being booked outright, because a practitioner
 * needs to be able to decline a booking that is not appropriate for them - and
 * on this platform that judgement matters more than booking convenience.
 */
public enum AppointmentStatus {

    /** Patient has booked; the practitioner has not responded yet. */
    REQUESTED,

    /** The practitioner accepted. This is the state that means "it's happening". */
    CONFIRMED,

    /** The practitioner declined. The slot is free again. */
    REJECTED,

    /** Called off by either side after being confirmed. */
    CANCELLED,

    /** It happened. */
    COMPLETED,

    /** The patient did not attend. */
    NO_SHOW;

    /**
     * The statuses that occupy a slot.
     *
     * <p>This set is the Java mirror of the {@code WHERE} clause on the
     * {@code appointments_no_overlap_per_psychiatrist} exclusion constraint in
     * migration V11. The two must stay in step: the database is what actually
     * prevents double booking, and this is what lets us show a slot as taken
     * before the user tries it.
     *
     * <p>REJECTED and CANCELLED are absent on purpose, so a declined or called
     * off slot becomes bookable again.
     */
    public static final Set<AppointmentStatus> OCCUPYING_A_SLOT =
            Set.of(REQUESTED, CONFIRMED, COMPLETED);

    public boolean occupiesSlot() {
        return OCCUPYING_A_SLOT.contains(this);
    }
}
