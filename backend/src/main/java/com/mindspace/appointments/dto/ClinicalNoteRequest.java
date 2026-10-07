package com.mindspace.appointments.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A practitioner writing up a session.
 *
 * @param body             the note text; encrypted before it is stored
 * @param shareWithPatient whether the patient may read it
 */
public record ClinicalNoteRequest(

        @NotBlank(message = "Please write the note before saving.")
        @Size(max = 20000, message = "Please keep the note under 20000 characters.")
        String body,

        boolean shareWithPatient
) {
}
