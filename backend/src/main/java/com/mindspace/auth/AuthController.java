package com.mindspace.auth;

import com.mindspace.auth.dto.CurrentUserResponse;
import com.mindspace.auth.dto.ForgotPasswordRequest;
import com.mindspace.auth.dto.LoginRequest;
import com.mindspace.auth.dto.RefreshRequest;
import com.mindspace.auth.dto.SignOutEverywhereResponse;
import com.mindspace.common.dto.StatusResponse;
import com.mindspace.auth.dto.ResetPasswordRequest;
import com.mindspace.auth.dto.SignupRequest;
import com.mindspace.auth.dto.TokenResponse;
import com.mindspace.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


/**
 * The sign-up and sign-in endpoints.
 *
 * <p>These are the only endpoints in the application that unauthenticated
 * callers may POST to, which is why they are listed explicitly in
 * SecurityConfig. Everything else is denied by default.
 *
 * <p>This controller is intentionally thin: it validates input, pulls the
 * client's IP and user agent off the request, and calls the service. All rules
 * live in AuthService, so there is one place to read to understand how sign-in
 * works.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/signup")
    @Operation(summary = "Create an account",
            description = "Creates a patient account, or a pending practitioner application "
                    + "when applyAsPsychiatrist is true.")
    public ResponseEntity<TokenResponse> signup(@Valid @RequestBody SignupRequest request,
                                                HttpServletRequest httpRequest) {
        TokenResponse response = authService.signup(
                request, httpRequest.getHeader("User-Agent"), clientIpOf(httpRequest));
        return ResponseEntity.ok(response);
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in",
            description = "Returns an access token and a refresh token. Locks the account "
                    + "for 15 minutes after 5 consecutive failures.")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request,
                                               HttpServletRequest httpRequest) {
        TokenResponse response = authService.login(
                request, httpRequest.getHeader("User-Agent"), clientIpOf(httpRequest));
        return ResponseEntity.ok(response);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Exchange a refresh token for a new pair",
            description = "Refresh tokens are single use. Presenting an already-used token "
                    + "revokes every session for that account.")
    public ResponseEntity<TokenResponse> refresh(@Valid @RequestBody RefreshRequest request,
                                                 HttpServletRequest httpRequest) {
        TokenResponse response = authService.refresh(
                request.refreshToken(), httpRequest.getHeader("User-Agent"), clientIpOf(httpRequest));
        return ResponseEntity.ok(response);
    }

    @PostMapping("/logout")
    @Operation(summary = "Sign out of this device")
    public ResponseEntity<StatusResponse> logout(@Valid @RequestBody RefreshRequest request) {
        authService.logout(request.refreshToken());
        return ResponseEntity.ok(new StatusResponse("SIGNED_OUT"));
    }

    @GetMapping("/me")
    @Operation(summary = "Who is signed in",
            description = "The signed-in user's profile, theme, roles and permissions. "
                    + "Called once when the app loads.")
    public ResponseEntity<CurrentUserResponse> me(@AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(authService.currentUser(caller.id()));
    }

    @PostMapping("/logout-everywhere")
    @Operation(summary = "Sign out of every device")
    public ResponseEntity<SignOutEverywhereResponse> logoutEverywhere(
            @AuthenticationPrincipal AuthenticatedUser caller) {
        int revoked = authService.logoutEverywhere(caller.id());
        return ResponseEntity.ok(new SignOutEverywhereResponse("SIGNED_OUT", revoked));
    }

    @PostMapping("/verify-email")
    @Operation(summary = "Confirm an email address using the emailed token")
    public ResponseEntity<StatusResponse> verifyEmail(@RequestParam String token) {
        authService.verifyEmail(token);
        return ResponseEntity.ok(new StatusResponse("EMAIL_VERIFIED"));
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Request a password reset link",
            description = "Always reports success, whether or not the address is registered, "
                    + "so this endpoint cannot be used to discover who has an account.")
    public ResponseEntity<StatusResponse> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        authService.requestPasswordReset(request.email());
        return ResponseEntity.ok(new StatusResponse("RESET_EMAIL_SENT_IF_ACCOUNT_EXISTS"));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Set a new password using the emailed token",
            description = "Also signs the account out of every device.")
    public ResponseEntity<StatusResponse> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request.token(), request.newPassword());
        return ResponseEntity.ok(new StatusResponse("PASSWORD_UPDATED"));
    }

    /**
     * Works out the caller's IP address.
     *
     * <p>In production the app sits behind Cloudflare and a load balancer, so
     * the socket address is the proxy, not the user. X-Forwarded-For carries
     * the original address, and its first entry is the client.
     *
     * <p>Important caveat: this header can be forged by the client if the proxy
     * does not overwrite it. We use these values for audit context and rate
     * limiting only - never as an authorization decision.
     */
    private String clientIpOf(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
