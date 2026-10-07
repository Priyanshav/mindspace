package com.mindspace.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mindspace.common.error.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * What the API returns when a signed-in user asks for something they are not
 * allowed to have.
 *
 * <p>Distinct from {@link JsonAuthenticationEntryPoint}: this one means the
 * token was fine and the permission was missing. Retrying will not help, so the
 * frontend should show a message rather than attempt a token refresh.
 *
 * <p>The message never names the permission that was missing. Telling a caller
 * "you need appointment:notes:read" hands them a map of the permission model to
 * work through.
 */
@Component
public class JsonAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    public JsonAccessDeniedHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(HttpServletRequest request,
                       HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        objectMapper.writeValue(
                response.getOutputStream(),
                ApiErrorResponse.of("FORBIDDEN", "You do not have access to this."));
    }
}
