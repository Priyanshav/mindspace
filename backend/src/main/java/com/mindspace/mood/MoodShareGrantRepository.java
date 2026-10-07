package com.mindspace.mood;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MoodShareGrantRepository extends JpaRepository<MoodShareGrant, UUID> {

    /**
     * The live grant for one patient/practitioner pair, if there is one.
     *
     * <p>{@code RevokedAtIsNull} is the whole point: a revoked grant must not
     * count as permission. Leaving it off would mean withdrawing consent had no
     * effect, which is the most serious thing that could go wrong here.
     */
    Optional<MoodShareGrant> findByPatientUserIdAndPsychiatristProfileIdAndRevokedAtIsNull(
            UUID patientUserId, UUID psychiatristProfileId);

    /** Everyone this patient currently shares with, for the settings screen. */
    List<MoodShareGrant> findByPatientUserIdAndRevokedAtIsNull(UUID patientUserId);

    /** Every patient sharing with this practitioner, for their dashboard. */
    List<MoodShareGrant> findByPsychiatristProfileIdAndRevokedAtIsNull(UUID psychiatristProfileId);
}
