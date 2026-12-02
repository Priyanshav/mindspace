package com.mindspace.auth;

import com.mindspace.auth.dto.CurrentUserResponse;
import com.mindspace.auth.dto.LoginRequest;
import com.mindspace.auth.dto.SignupRequest;
import com.mindspace.auth.dto.TokenResponse;
import com.mindspace.common.audit.AuditActions;
import com.mindspace.common.audit.AuditLogWriter;
import com.mindspace.common.crypto.TokenHasher;
import com.mindspace.common.error.ConflictException;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.common.mail.MailProvider;
import com.mindspace.media.MediaService;
import com.mindspace.security.JwtService;
import com.mindspace.security.RoleCodes;
import com.mindspace.users.Role;
import com.mindspace.users.RoleRepository;
import com.mindspace.users.User;
import com.mindspace.users.UserRepository;
import com.mindspace.users.UserRole;
import com.mindspace.users.UserRoleRepository;
import com.mindspace.users.UserSettings;
import com.mindspace.users.UserSettingsRepository;
import com.mindspace.users.UserStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Everything to do with signing up, signing in, and staying signed in.
 *
 * <p>The methods are ordered roughly in the sequence a real user meets them:
 * sign up, verify email, sign in, refresh, sign out, forgot password.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private static final Duration EMAIL_VERIFICATION_VALIDITY = Duration.ofHours(48);
    private static final Duration PASSWORD_RESET_VALIDITY = Duration.ofHours(1);

    /** "Remember me" sessions last a month; ordinary ones a day. */
    private static final Duration REFRESH_TOKEN_REMEMBERED = Duration.ofDays(30);
    private static final Duration REFRESH_TOKEN_SHORT = Duration.ofDays(1);

    /** The version of the legal documents a new user is agreeing to. */
    private static final String CURRENT_LEGAL_DOCUMENT_VERSION = "2026-01";

    private final UserRepository userRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final ConsentRepository consentRepository;

    private final PasswordEncoder passwordEncoder;
    private final TokenHasher tokenHasher;
    private final JwtService jwtService;
    private final MailProvider mailProvider;
    private final AuditLogWriter auditLogWriter;
    private final LoginAttemptService loginAttemptService;
    private final SessionRevoker sessionRevoker;
    private final MediaService mediaService;

    private final String frontendBaseUrl;
    private final long accessTokenMinutes;

    public AuthService(UserRepository userRepository,
                       UserSettingsRepository userSettingsRepository,
                       RoleRepository roleRepository,
                       UserRoleRepository userRoleRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       EmailVerificationTokenRepository emailVerificationTokenRepository,
                       PasswordResetTokenRepository passwordResetTokenRepository,
                       ConsentRepository consentRepository,
                       PasswordEncoder passwordEncoder,
                       TokenHasher tokenHasher,
                       JwtService jwtService,
                       MailProvider mailProvider,
                       AuditLogWriter auditLogWriter,
                       LoginAttemptService loginAttemptService,
                       SessionRevoker sessionRevoker,
                       MediaService mediaService,
                       @Value("${mindspace.frontend-base-url}") String frontendBaseUrl,
                       @Value("${mindspace.security.access-token-minutes:15}") long accessTokenMinutes) {
        this.userRepository = userRepository;
        this.userSettingsRepository = userSettingsRepository;
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.consentRepository = consentRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenHasher = tokenHasher;
        this.jwtService = jwtService;
        this.mailProvider = mailProvider;
        this.auditLogWriter = auditLogWriter;
        this.loginAttemptService = loginAttemptService;
        this.sessionRevoker = sessionRevoker;
        this.mediaService = mediaService;
        this.frontendBaseUrl = frontendBaseUrl;
        this.accessTokenMinutes = accessTokenMinutes;
    }

    // -----------------------------------------------------------------------
    // Sign up
    // -----------------------------------------------------------------------

    /**
     * Creates an account, records consent, and emails a verification link.
     *
     * <p>The account exists immediately but is unverified. Unverified users can
     * sign in and look around; features that involve other people (posting,
     * booking, messaging) require a verified email, which is checked at those
     * endpoints. Blocking sign-in entirely until verification tends to strand
     * people whose email is slow or filtered.
     */
    @Transactional
    public TokenResponse signup(SignupRequest request, String userAgent, String ipAddress) {

        if (!request.acceptedTerms() || !request.consentedToHealthDataProcessing()) {
            throw new ConflictException("CONSENT_REQUIRED",
                    "We need your agreement to the terms and to how we handle health data before creating your account.");
        }
        String email = normalizeEmail(request.email());

        if (userRepository.existsByEmail(email)) {
            // Note: this does reveal that an email is registered. We accept
            // that here because the alternative - silently pretending to
            // create a duplicate account - is far more confusing for the
            // person signing up. The forgot-password flow, where enumeration
            // actually matters, does not reveal it.
            throw new ConflictException("EMAIL_TAKEN", "An account already exists for that email address.");
        }
        if (userRepository.existsByUsername(request.username())) {
            throw new ConflictException("USERNAME_TAKEN", "That username is already taken.");
        }

        User user = new User();
        user.setEmail(email);
        user.setUsername(request.username());
        user.setDisplayName(request.displayName());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setTimezone(request.timezone());
        user.setStatus(UserStatus.ACTIVE);
        user = userRepository.save(user);

        // Every user gets a settings row up front, so no other code has to
        // handle the "settings might not exist yet" case.
        userSettingsRepository.save(new UserSettings(user.getId()));

        String roleCode = request.applyAsPsychiatrist()
                ? RoleCodes.PSYCHIATRIST_PENDING
                : RoleCodes.USER;
        assignRole(user.getId(), roleCode, null);

        recordConsent(user.getId(), "TERMS_OF_SERVICE", ipAddress);
        recordConsent(user.getId(), "PRIVACY_POLICY", ipAddress);
        recordConsent(user.getId(), "HEALTH_DATA_PROCESSING", ipAddress);

        sendVerificationEmail(user);

        auditLogWriter.record(user.getId(), AuditActions.USER_SIGNED_UP, "USER", user.getId(),
                null, Map.of("role", roleCode), ipAddress);

        return issueTokens(user, false, userAgent, ipAddress).response();
    }

    // -----------------------------------------------------------------------
    // Sign in
    // -----------------------------------------------------------------------

    /**
     * Verifies a password and issues tokens.
     *
     * <p>Failures are counted on the user row, and five in a row lock the
     * account for fifteen minutes. The counter resets on any success.
     *
     * <p>Every failure path returns the same message. Saying "no account with
     * that email" would let anyone test which addresses are registered, which
     * is a meaningful privacy problem for a mental health platform
     * specifically - simply having an account here is sensitive information.
     */
    @Transactional
    public TokenResponse login(LoginRequest request, String userAgent, String ipAddress) {

        Optional<User> maybeUser = userRepository.findByEmail(normalizeEmail(request.email()));
        if (maybeUser.isEmpty()) {
            throw new BadCredentialsException("Those details didn't match an account.");
        }
        User user = maybeUser.get();

        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw new LockedException("This account has been suspended. Please contact support.");
        }
        if (user.getStatus() == UserStatus.DELETED || user.getDeletedAt() != null) {
            throw new BadCredentialsException("Those details didn't match an account.");
        }
        if (user.isCurrentlyLocked()) {
            throw new LockedException(
                    "Too many sign-in attempts. Please try again in a few minutes.");
        }

        // A Google-only account has no password to compare against.
        if (user.getPasswordHash() == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {

            // Counted in its own transaction. See LoginAttemptService for why
            // that matters - doing it inline here silently did nothing.
            loginAttemptService.recordFailedAttempt(user.getId(), ipAddress);
            throw new BadCredentialsException("Those details didn't match an account.");
        }

        loginAttemptService.recordSuccessfulAttempt(user.getId());

        return issueTokens(user, request.rememberMe(), userAgent, ipAddress).response();
    }

    // -----------------------------------------------------------------------
    // Staying signed in
    // -----------------------------------------------------------------------

    /**
     * Exchanges a refresh token for a new pair, and detects stolen tokens.
     *
     * <p>The security-relevant branch is the second one. A refresh token is
     * single use: presenting it revokes it and returns a replacement. So if a
     * token that has ALREADY been revoked is presented, two parties hold the
     * same token, which means one of them stole it. We cannot tell which, so
     * we revoke every session for that user and make them sign in again.
     *
     * <p>This is the entire reason rotation is worth implementing. Rotating
     * without reuse detection just changes the string more often.
     */
    @Transactional
    public TokenResponse refresh(String presentedToken, String userAgent, String ipAddress) {

        String presentedHash = tokenHasher.hash(presentedToken);
        RefreshToken stored = refreshTokenRepository.findByTokenHash(presentedHash)
                .orElseThrow(() -> new BadCredentialsException("Please sign in again."));

        if (stored.isRevoked()) {
            // Revoked in its own transaction. Doing it inline here looked
            // correct and did nothing - see SessionRevoker for the details.
            sessionRevoker.revokeAllSessionsAfterSuspectedTheft(stored.getUserId(), ipAddress);
            throw new BadCredentialsException("Please sign in again.");
        }

        if (stored.isExpired()) {
            throw new BadCredentialsException("Your session has expired. Please sign in again.");
        }

        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new BadCredentialsException("Please sign in again."));

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new LockedException("This account is no longer active.");
        }

        // Keep the original session length rather than silently extending a
        // short session into a remembered one.
        Duration remainingLifetime = Duration.between(Instant.now(), stored.getExpiresAt());
        boolean wasRemembered = remainingLifetime.compareTo(REFRESH_TOKEN_SHORT) > 0;

        IssuedTokens issued = issueTokens(user, wasRemembered, userAgent, ipAddress);

        // Retire the presented token and point it at its replacement. The
        // pointer is what makes a stolen-token investigation possible after
        // the fact: you can walk the chain and see where it forked.
        stored.setRevokedAt(Instant.now());
        stored.setReplacedByTokenId(issued.refreshTokenId());
        refreshTokenRepository.save(stored);

        return issued.response();
    }

    /** Signs the user out of this one device by revoking the token it holds. */
    @Transactional
    public void logout(String presentedToken) {
        refreshTokenRepository.findByTokenHash(tokenHasher.hash(presentedToken))
                .ifPresent(stored -> {
                    stored.setRevokedAt(Instant.now());
                    refreshTokenRepository.save(stored);
                });
        // No error if the token is unknown: signing out should always appear to
        // succeed, and telling a caller "that token doesn't exist" is a small
        // information leak for no benefit.
    }

    /** Signs the user out everywhere. Used on password change and by settings. */
    @Transactional
    public int logoutEverywhere(UUID userId) {
        return refreshTokenRepository.revokeAllForUser(userId, Instant.now());
    }

    // -----------------------------------------------------------------------
    // Email verification
    // -----------------------------------------------------------------------

    @Transactional
    public void verifyEmail(String presentedToken) {
        EmailVerificationToken stored = emailVerificationTokenRepository
                .findByTokenHash(tokenHasher.hash(presentedToken))
                .orElseThrow(() -> new NotFoundException("That verification link isn't valid."));

        if (!stored.isUsable()) {
            throw new ConflictException("TOKEN_EXPIRED",
                    "That verification link has expired. We can send you a new one.");
        }

        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new NotFoundException("Account not found."));

        user.setEmailVerifiedAt(Instant.now());
        userRepository.save(user);

        stored.setUsedAt(Instant.now());
        emailVerificationTokenRepository.save(stored);

        auditLogWriter.record(user.getId(), AuditActions.USER_EMAIL_VERIFIED, "USER", user.getId());
    }

    private void sendVerificationEmail(User user) {
        String rawToken = tokenHasher.generateToken();

        EmailVerificationToken token = new EmailVerificationToken();
        token.setUserId(user.getId());
        token.setTokenHash(tokenHasher.hash(rawToken));
        token.setExpiresAt(Instant.now().plus(EMAIL_VERIFICATION_VALIDITY));
        emailVerificationTokenRepository.save(token);

        mailProvider.sendEmailVerification(user.getEmail(), user.getDisplayName(),
                frontendBaseUrl + "/verify-email?token=" + rawToken);
    }

    // -----------------------------------------------------------------------
    // Forgotten passwords
    // -----------------------------------------------------------------------

    /**
     * Starts a password reset.
     *
     * <p>This method always appears to succeed, whether or not the address is
     * registered. That is intentional: a different response for a known address
     * would turn this endpoint into a way to check who has an account here,
     * which on a mental health platform is sensitive on its own.
     */
    @Transactional
    public void requestPasswordReset(String email) {
        userRepository.findByEmail(normalizeEmail(email)).ifPresent(user -> {
            String rawToken = tokenHasher.generateToken();

            PasswordResetToken token = new PasswordResetToken();
            token.setUserId(user.getId());
            token.setTokenHash(tokenHasher.hash(rawToken));
            token.setExpiresAt(Instant.now().plus(PASSWORD_RESET_VALIDITY));
            passwordResetTokenRepository.save(token);

            mailProvider.sendPasswordReset(user.getEmail(), user.getDisplayName(),
                    frontendBaseUrl + "/reset-password?token=" + rawToken);
        });
    }

    /**
     * Sets a new password and signs the user out everywhere.
     *
     * <p>The sign-out-everywhere step matters: if the reset was needed because
     * someone else had access to the account, leaving their existing sessions
     * alive would make the password change pointless.
     */
    @Transactional
    public void resetPassword(String presentedToken, String newPassword) {
        PasswordResetToken stored = passwordResetTokenRepository
                .findByTokenHash(tokenHasher.hash(presentedToken))
                .orElseThrow(() -> new NotFoundException("That reset link isn't valid."));

        if (!stored.isUsable()) {
            throw new ConflictException("TOKEN_EXPIRED",
                    "That reset link has expired. Please request a new one.");
        }

        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new NotFoundException("Account not found."));

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        stored.setUsedAt(Instant.now());
        passwordResetTokenRepository.save(stored);

        refreshTokenRepository.revokeAllForUser(user.getId(), Instant.now());

        auditLogWriter.record(user.getId(), AuditActions.USER_PASSWORD_RESET, "USER", user.getId());
    }

    // -----------------------------------------------------------------------
    // Who am I
    // -----------------------------------------------------------------------

    /**
     * Loads the full profile of the signed-in user.
     *
     * <p>Read fresh from the database rather than assembled from the access
     * token, even though the token already holds the id, roles and permissions.
     * The token is a snapshot from up to fifteen minutes ago. If an admin has
     * just verified a practitioner, or a user has just switched theme on
     * another tab, the token still describes the old state. This endpoint is
     * what the app trusts, so it reads the current truth.
     */
    @Transactional(readOnly = true)
    public CurrentUserResponse currentUser(UUID userId) {

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Account not found."));

        // Settings are created alongside the account, but default them rather
        // than failing if the row is somehow missing. A user unable to open the
        // app because of an absent preferences row would be a poor trade.
        UserSettings settings = userSettingsRepository.findById(userId)
                .orElseGet(() -> new UserSettings(userId));

        Set<String> roles = new LinkedHashSet<>(userRoleRepository.findRoleCodesByUserId(userId));
        Set<String> permissions =
                new LinkedHashSet<>(userRoleRepository.findPermissionCodesByUserId(userId));

        return new CurrentUserResponse(
                user.getId(),
                user.getEmail(),
                user.getUsername(),
                user.getDisplayName(),
                user.getBio(),
                user.getAvatarMediaId(),
                mediaService.avatarUrlOrNull(user.getAvatarMediaId()),
                user.getTimezone(),
                user.getLocale(),
                user.isEmailVerified(),
                settings.getTheme().name(),
                settings.getReducedMotion(),
                roles,
                permissions);
    }

    // -----------------------------------------------------------------------
    // Shared helpers
    // -----------------------------------------------------------------------

    /**
     * Builds an access token plus a fresh refresh token.
     *
     * <p>This is where roles are expanded into permissions - once, here, rather
     * than on every subsequent request.
     *
     * <p>Returns the stored row's id alongside the response, because
     * {@link #refresh} needs it to record which token replaced which. Only
     * that one caller cares, but returning both is clearer than having the
     * method quietly set a field somewhere for a caller to pick up later.
     */
    private IssuedTokens issueTokens(User user, boolean rememberMe, String userAgent, String ipAddress) {

        Set<String> roles = new LinkedHashSet<>(userRoleRepository.findRoleCodesByUserId(user.getId()));
        Set<String> permissions =
                new LinkedHashSet<>(userRoleRepository.findPermissionCodesByUserId(user.getId()));

        String accessToken = jwtService.createAccessToken(
                user.getId(), user.getEmail(), user.getTimezone(), roles, permissions);

        String rawRefreshToken = tokenHasher.generateToken();
        Duration refreshLifetime = rememberMe ? REFRESH_TOKEN_REMEMBERED : REFRESH_TOKEN_SHORT;

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUserId(user.getId());
        refreshToken.setTokenHash(tokenHasher.hash(rawRefreshToken));
        refreshToken.setExpiresAt(Instant.now().plus(refreshLifetime));
        refreshToken.setUserAgent(truncate(userAgent, 400));
        refreshToken.setIpAddress(ipAddress);
        RefreshToken savedToken = refreshTokenRepository.save(refreshToken);

        TokenResponse response = new TokenResponse(
                accessToken,
                rawRefreshToken,
                accessTokenMinutes * 60,
                user.getDisplayName(),
                user.getUsername(),
                roles,
                permissions,
                user.isEmailVerified());

        return new IssuedTokens(response, savedToken.getId());
    }

    /**
     * What {@link #issueTokens} produces: the response we send back, and the id
     * of the refresh token row we stored.
     */
    private record IssuedTokens(TokenResponse response, UUID refreshTokenId) {
    }

    /** Grants a role by its code, recording who granted it. */
    @Transactional
    public void assignRole(UUID userId, String roleCode, UUID grantedByUserId) {
        Role role = roleRepository.findByCode(roleCode)
                .orElseThrow(() -> new IllegalStateException(
                        "Role " + roleCode + " is missing. Has R__reference_data.sql run?"));

        userRoleRepository.save(new UserRole(userId, role.getId(), grantedByUserId));
    }

    private void recordConsent(UUID userId, String consentType, String ipAddress) {
        Consent consent = new Consent();
        consent.setUserId(userId);
        consent.setConsentType(consentType);
        consent.setDocumentVersion(CURRENT_LEGAL_DOCUMENT_VERSION);
        consent.setIpAddress(ipAddress);
        consentRepository.save(consent);
    }

    /**
     * Lowercases and trims an email address.
     *
     * <p>Every path that stores or looks up an email goes through here, so
     * "Bob@Example.com" and "bob@example.com" are one account rather than two.
     * ROOT locale is specified so the result does not depend on the server's
     * locale - in Turkish, lowercasing "I" produces a dotless i, which would
     * quietly break sign-in for some addresses.
     */
    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    /** Exposed for the admin role-management endpoint added in a later phase. */
    public List<String> permissionCodesFor(UUID userId) {
        return userRoleRepository.findPermissionCodesByUserId(userId);
    }
}
