package com.mindspace.psychiatrists.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Open or close a practitioner's books.
 *
 * <p>{@code Boolean} with {@code @NotNull} rather than a primitive, for the
 * same reason as RecordOutcomeRequest: this endpoint previously read an
 * untyped map, so a missing or misspelled key silently became false and
 * CLOSED a practitioner's books. They would find out when patients stopped
 * booking. A missing field is now a 400 that says which field.
 *
 * @param acceptingNewPatients true to appear in search and take bookings,
 *                             false to hide from search. Required.
 */
public record SetAcceptingRequest(
        @NotNull(message = "Please say whether you are accepting new patients.")
        Boolean acceptingNewPatients) {
}
