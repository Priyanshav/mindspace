package com.mindspace.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Creates and reads the short-lived access token.
 *
 * <p><b>Why the token carries the user's permissions.</b> Every request needs to
 * know what the caller may do. Looking that up in the database on each request
 * would add a three-table join to every single API call. Instead we expand the
 * permissions once at sign-in and embed them in the token, so authorization
 * becomes a set lookup in memory.
 *
 * <p>The cost of that choice is staleness: if an admin revokes a permission,
 * the change only takes effect when the user's current access token expires.
 * That is why access tokens live 15 minutes and not 15 hours. For changes that
 * must apply instantly - suspending an account, detecting token theft - we
 * revoke the refresh tokens, which cuts the session at the next refresh.
 *
 * <p>Refresh tokens are deliberately NOT JWTs. They are opaque random strings
 * stored (hashed) in the database, because a refresh token must be revocable,
 * and revoking a self-contained JWT means keeping a denylist anyway.
 */
@Service
public class JwtService {

    private static final String CLAIM_EMAIL = "email";
    private static final String CLAIM_TIMEZONE = "tz";
    private static final String CLAIM_ROLES = "roles";
    private static final String CLAIM_PERMISSIONS = "perms";

    private final SecretKey signingKey;
    private final Duration accessTokenTtl;
    private final String issuer;

    public JwtService(
            @Value("${mindspace.security.jwt-secret}") String secret,
            @Value("${mindspace.security.access-token-minutes:15}") long accessTokenMinutes,
            @Value("${mindspace.security.jwt-issuer:mindspace}") String issuer) {

        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            // Refuse to start rather than sign tokens with a weak key.
            throw new IllegalStateException(
                    "mindspace.security.jwt-secret must be at least 32 characters.");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.accessTokenTtl = Duration.ofMinutes(accessTokenMinutes);
        this.issuer = issuer;
    }

    /** Mints an access token for a user who has just proved who they are. */
    public String createAccessToken(UUID userId,
                                    String email,
                                    String timezone,
                                    Set<String> roles,
                                    Set<String> permissions) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(userId.toString())
                .issuer(issuer)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessTokenTtl)))
                .claim(CLAIM_EMAIL, email)
                .claim(CLAIM_TIMEZONE, timezone)
                .claim(CLAIM_ROLES, List.copyOf(roles))
                .claim(CLAIM_PERMISSIONS, List.copyOf(permissions))
                .signWith(signingKey)
                .compact();
    }

    /**
     * Verifies a token's signature and expiry, then rebuilds the caller.
     *
     * <p>Returns null for any invalid token. The caller treats null as "not
     * signed in"; we do not distinguish between an expired token, a forged
     * signature and a malformed string, because that difference is only useful
     * to an attacker.
     */
    public AuthenticatedUser parseAccessToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(issuer)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            return new AuthenticatedUser(
                    UUID.fromString(claims.getSubject()),
                    claims.get(CLAIM_EMAIL, String.class),
                    claims.get(CLAIM_TIMEZONE, String.class),
                    toStringSet(claims.get(CLAIM_ROLES)),
                    toStringSet(claims.get(CLAIM_PERMISSIONS)));
        } catch (Exception ex) {
            return null;
        }
    }

    /** Claims come back from the JWT library as a raw List. */
    private Set<String> toStringSet(Object claimValue) {
        if (!(claimValue instanceof List<?> rawList)) {
            return Set.of();
        }
        Set<String> values = new LinkedHashSet<>();
        for (Object item : rawList) {
            values.add(String.valueOf(item));
        }
        return values;
    }
}
