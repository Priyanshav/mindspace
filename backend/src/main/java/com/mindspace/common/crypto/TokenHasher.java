package com.mindspace.common.crypto;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Generates and hashes the random tokens used for refresh, email verification
 * and password reset.
 *
 * <p>Why SHA-256 here, when passwords use Argon2: these tokens are 256 bits of
 * output from a secure random generator, so they cannot be guessed or brute
 * forced. Argon2's deliberate slowness protects short human-chosen passwords,
 * and would only add latency here. Passwords and random tokens are genuinely
 * different problems.
 *
 * <p>What matters is that we store the hash, never the token. A leak of these
 * tables does not let anyone log in.
 */
@Component
public class TokenHasher {

    private static final int TOKEN_LENGTH_BYTES = 32;
    private final SecureRandom secureRandom = new SecureRandom();

    /** Creates a new URL-safe random token to hand to the client. */
    public String generateToken() {
        byte[] bytes = new byte[TOKEN_LENGTH_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Returns the lowercase hex SHA-256 of a token, which is what we store. */
    public String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
