package com.mindspace.users;

import com.mindspace.common.audit.AuditLogWriter;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.users.dto.SettingsResponse;
import com.mindspace.users.dto.UpdateSettingsRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Reading and writing a user's own preferences.
 *
 * <p>WHY THIS EXISTS AT ALL
 *
 * <p>It did not, for most of this build. {@link ThemePreference} was declared,
 * stored, seeded and returned by {@code GET /api/auth/me} - but nothing ever
 * wrote it. The theme picker in the client saved to localStorage and called no
 * endpoint, so a user's choice did not follow them to another device, which is
 * the one thing the enum's own javadoc promised it would do.
 *
 * <p>It was easy to miss because it worked. The picker changed the colours
 * immediately and remembered them on that browser. Nothing errored. The gap
 * only showed up when the theme was read back on a different device.
 */
@Service
@RequiredArgsConstructor
public class UserSettingsService {

    private final UserSettingsRepository userSettingsRepository;
    private final AuditLogWriter auditLogWriter;

    @Transactional(readOnly = true)
    public SettingsResponse mySettings(UUID userId) {
        UserSettings settings = load(userId);
        return new SettingsResponse(settings.getTheme(), settings.getReducedMotion());
    }

    /**
     * Applies a partial update.
     *
     * <p>Not audited. A theme change is not a security event, and writing an
     * audit row every time somebody tries the six themes in turn would bury
     * the rows that matter. Preferences that DO have security meaning - the
     * mood-sharing grants - live in their own service with their own audit
     * trail.
     */
    @Transactional
    public SettingsResponse updateMySettings(UUID userId, UpdateSettingsRequest request) {

        UserSettings settings = load(userId);

        // Null means "not included in this request", which is different from
        // "set it to nothing". Only reducedMotion can genuinely be cleared,
        // and that needs its own explicit endpoint if we ever want it, rather
        // than overloading null here to mean two things.
        if (request.theme() != null) {
            settings.setTheme(request.theme());
        }
        if (request.reducedMotion() != null) {
            settings.setReducedMotion(request.reducedMotion());
        }

        settings.setUpdatedAt(Instant.now());
        userSettingsRepository.save(settings);

        return new SettingsResponse(settings.getTheme(), settings.getReducedMotion());
    }

    /**
     * Finds the settings row for a user.
     *
     * <p>Every user gets one at signup, so a missing row means the data is
     * inconsistent rather than the user being new. That is worth a clear
     * error instead of quietly creating one here and hiding the problem.
     */
    private UserSettings load(UUID userId) {
        return userSettingsRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("We couldn't find your settings."));
    }
}
