package com.mindspace.security;

/**
 * The five role codes, matching the roles table seeded by
 * R__reference_data.sql.
 *
 * <p>Note there is no GUEST constant. "Guest" is not a role and no guest
 * account exists - it simply means an unauthenticated request, and
 * {@link SecurityConfig} lists exactly which endpoints those may reach.
 * Modelling a guest as a role would have meant issuing tokens to people who
 * never signed in.
 */
public final class RoleCodes {

    private RoleCodes() {
    }

    public static final String SUPER_ADMIN = "SUPER_ADMIN";
    public static final String MODERATOR = "MODERATOR";
    public static final String PSYCHIATRIST_PENDING = "PSYCHIATRIST_PENDING";
    public static final String PSYCHIATRIST_VERIFIED = "PSYCHIATRIST_VERIFIED";
    public static final String USER = "USER";
}
