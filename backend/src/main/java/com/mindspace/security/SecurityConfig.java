package com.mindspace.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * The security rules for the whole API.
 *
 * <p>The single most important line in this file is {@code anyRequest().authenticated()}
 * at the end of the rule list. It makes the API <b>default-deny</b>: a new
 * endpoint is locked until someone deliberately opens it. The opposite
 * arrangement - default-allow with a list of protected paths - means every new
 * endpoint is public until somebody remembers to protect it, and eventually
 * somebody does not.
 *
 * <p>Everything listed as public above it is there because a person who has not
 * signed in genuinely needs it: the marketing pages' data, the public feed,
 * sign-up, sign-in, and the crisis resources - which must be reachable by
 * anyone, always, signed in or not.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JsonAuthenticationEntryPoint jsonAuthenticationEntryPoint;
    private final JsonAccessDeniedHandler jsonAccessDeniedHandler;
    private final String allowedOriginsProperty;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          JsonAuthenticationEntryPoint jsonAuthenticationEntryPoint,
                          JsonAccessDeniedHandler jsonAccessDeniedHandler,
                          @Value("${mindspace.security.allowed-origins}") String allowedOriginsProperty) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.jsonAuthenticationEntryPoint = jsonAuthenticationEntryPoint;
        this.jsonAccessDeniedHandler = jsonAccessDeniedHandler;
        this.allowedOriginsProperty = allowedOriginsProperty;
    }

    /**
     * Argon2id for password hashing.
     *
     * <p>Argon2 is memory-hard: verifying a password deliberately costs memory
     * as well as CPU, which is what makes large-scale offline cracking with
     * GPUs expensive. These are the current Spring Security defaults
     * (19 MiB memory, 2 iterations, 1 thread) and they are a reasonable balance
     * between resistance and sign-in latency.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // CSRF protection is disabled because this API is stateless and
            // authenticated with a Bearer header, not a cookie. A CSRF attack
            // relies on the browser attaching credentials automatically, which
            // it does for cookies and does not do for an Authorization header.
            // If any cookie-based flow is ever added, CSRF must come back on
            // for that flow.
            .csrf(csrf -> csrf.disable())

            .cors(cors -> cors.configurationSource(corsConfigurationSource()))

            // No server-side sessions. Every request carries its own token,
            // which is what allows any number of backend copies to run behind
            // a load balancer without sharing session state.
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

            .authorizeHttpRequests(auth -> auth
                // --- Operational endpoints ---
                .requestMatchers("/health", "/actuator/health/**").permitAll()

                // --- API documentation (dev and staging only; see prod config) ---
                .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()

                // --- Signing up and signing in ---
                .requestMatchers(
                        "/api/auth/signup",
                        "/api/auth/login",
                        "/api/auth/refresh",
                        "/api/auth/verify-email",
                        "/api/auth/forgot-password",
                        "/api/auth/reset-password").permitAll()
                .requestMatchers("/oauth2/**", "/login/oauth2/**").permitAll()

                // --- Crisis resources. Reachable by anyone, always. ---
                .requestMatchers(HttpMethod.GET, "/api/support/resources").permitAll()

                // --- Public read-only browsing for guests ---
                .requestMatchers(HttpMethod.GET, "/api/feed/public").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/psychiatrists").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/content/published").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/plans").permitAll()

                // --- Locally stored media, in development ---
                //
                // A signed URL IS the credential here, exactly as it is with a
                // real object store. This has to be reachable without a token
                // because an <img> or <video> tag cannot send an Authorization
                // header - which is the entire reason signed URLs exist.
                //
                // Without this line, every locally stored image returned 401
                // and the whole media feature appeared broken in development
                // while looking fine in the code. The signature covers the
                // storage key and the expiry, so a link cannot be edited to
                // point elsewhere or to last longer. In production these URLs
                // point at the bucket and this route is never called; the
                // controller returns 404 when the live provider is not the
                // local one.
                .requestMatchers(HttpMethod.GET, "/api/media/local/**").permitAll()

                // --- Billing provider callbacks ---
                // Not "unprotected": the webhook controller verifies the
                // provider's signature on the raw body. It cannot use a JWT
                // because the caller is Stripe, not a signed-in user.
                .requestMatchers(HttpMethod.POST, "/api/billing/webhook").permitAll()

                // --- Everything else requires a valid token ---
                .anyRequest().authenticated())

            // Without this block, Spring Security answers both "no token" and
            // "not allowed" with a bodyless 403, and the frontend cannot tell
            // an expired session from a genuine permission problem. See
            // JsonAuthenticationEntryPoint for why that distinction matters.
            .exceptionHandling(exceptions -> exceptions
                    .authenticationEntryPoint(jsonAuthenticationEntryPoint)
                    .accessDeniedHandler(jsonAccessDeniedHandler))

            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            .httpBasic(basic -> basic.disable())
            .formLogin(form -> form.disable());

        return http.build();
    }

    /**
     * CORS locked to a known list of origins, read from configuration.
     *
     * <p>Never a wildcard. In production this is the real frontend domain and
     * nothing else, so another website cannot make authenticated calls to this
     * API from a visitor's browser.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        List<String> allowedOrigins = Arrays.stream(allowedOriginsProperty.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();

        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
