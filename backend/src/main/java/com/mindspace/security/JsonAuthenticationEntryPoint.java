package com.mindspace.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mindspace.common.error.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * What the API returns when a request arrives with no token, or a token it
 * cannot trust.
 *
 * <p>Spring Security's default here is a 403 with an empty body. That is wrong
 * in two ways for us.
 *
 * <p>First, the status. 401 means "I don't know who you are, try again with
 * credentials"; 403 means "I know who you are and the answer is still no". A
 * request with an expired access token is the first case, and the frontend
 * needs to be able to tell: on a 401 it silently refreshes the token and
 * retries, and on a 403 it shows "you don't have access to this". With 403 for
 * both, every expired token dumps the user back onto the sign-in screen
 * mid-task, which on this platform could mean losing a half-written journal
 * entry.
 *
 * <p>Second, the body. An empty body forces the frontend to special-case these
 * responses, so we return the same {@link ApiErrorResponse} shape as every
 * other error.
 */
@Component
public class JsonAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    public JsonAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) throws IOException {

        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        // Deliberately says nothing about why the token was rejected. "Expired"
        // versus "bad signature" versus "unknown user" is useful feedback to
        // someone probing the API and of no use to a real user.
        objectMapper.writeValue(
                response.getOutputStream(),
                ApiErrorResponse.of("UNAUTHENTICATED", "Please sign in and try again."));
    }
}
