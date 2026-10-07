package com.mindspace.users;

import com.mindspace.security.AuthenticatedUser;
import com.mindspace.security.Permissions;
import com.mindspace.users.dto.SettingsResponse;
import com.mindspace.users.dto.UpdateSettingsRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me/settings")
@RequiredArgsConstructor
@Tag(name = "Settings", description = "A user's own preferences")
public class UserSettingsController {

    private final UserSettingsService userSettingsService;

    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.SETTINGS_WRITE_OWN + "')")
    @Operation(summary = "My preferences")
    public ResponseEntity<SettingsResponse> mine(
            @AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(userSettingsService.mySettings(caller.id()));
    }

    /**
     * PATCH rather than PUT, because this is a partial update: omitting a
     * field leaves it alone rather than clearing it. A PUT that quietly reset
     * the fields a client did not send would mean the theme picker wiped
     * somebody's reduced-motion choice.
     */
    @PatchMapping
    @PreAuthorize("hasAuthority('" + Permissions.SETTINGS_WRITE_OWN + "')")
    @Operation(summary = "Change my preferences",
            description = "Partial update. Omit a field to leave it unchanged. "
                    + "An unrecognised theme is rejected, because a theme with no "
                    + "matching CSS renders with no colours at all rather than "
                    + "falling back.")
    public ResponseEntity<SettingsResponse> update(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody UpdateSettingsRequest request) {
        return ResponseEntity.ok(userSettingsService.updateMySettings(caller.id(), request));
    }
}
