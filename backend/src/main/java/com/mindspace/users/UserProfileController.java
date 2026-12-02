package com.mindspace.users;

import com.mindspace.auth.dto.CurrentUserResponse;
import com.mindspace.common.dto.StatusResponse;
import com.mindspace.security.AuthenticatedUser;
import com.mindspace.security.Permissions;
import com.mindspace.users.dto.DeleteAccountRequest;
import com.mindspace.users.dto.UpdateAvatarRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me")
@RequiredArgsConstructor
@Tag(name = "Profile", description = "A user's own profile photo and account lifecycle")
public class UserProfileController {

    private final UserProfileService userProfileService;

    @PutMapping("/avatar")
    @PreAuthorize("hasAuthority('" + Permissions.PROFILE_WRITE_OWN + "')")
    @Operation(summary = "Set my profile photo",
            description = "Attaches an image asset uploaded via POST /api/media as the caller's avatar.")
    public ResponseEntity<CurrentUserResponse> setAvatar(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody UpdateAvatarRequest request) {
        return ResponseEntity.ok(
                userProfileService.updateAvatar(caller.id(), request.mediaAssetId()));
    }

    @DeleteMapping("/avatar")
    @PreAuthorize("hasAuthority('" + Permissions.PROFILE_WRITE_OWN + "')")
    @Operation(summary = "Remove my profile photo")
    public ResponseEntity<CurrentUserResponse> removeAvatar(
            @AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(userProfileService.removeAvatar(caller.id()));
    }

    @DeleteMapping
    @PreAuthorize("hasAuthority('" + Permissions.ACCOUNT_DELETE_OWN + "')")
    @Operation(summary = "Delete my account",
            description = "Removes check-ins, posts, comments, and assistant conversations, revokes "
                    + "every active session, and anonymises the account.")
    public ResponseEntity<StatusResponse> deleteAccount(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @RequestBody(required = false) DeleteAccountRequest request) {
        String password = request == null ? null : request.password();
        userProfileService.deleteOwnAccount(caller.id(), password);
        return ResponseEntity.ok(new StatusResponse("ACCOUNT_DELETED"));
    }
}
