package com.mindspace.common.error;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.mindspace.common.ai.AiUnavailableException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Turns exceptions into HTTP responses, in one place for the whole API.
 *
 * <p>The reason this class exists at all is the last method in it. Without a
 * catch-all, an unexpected exception would return a Spring stack trace to the
 * caller, which leaks class names, library versions and sometimes SQL. Here,
 * the stack trace goes to our logs and the caller gets a generic message and a
 * reference id they can quote to support.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(NotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiErrorResponse.of("NOT_FOUND", ex.getMessage()));
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleConflict(ConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiErrorResponse.of(ex.getCode(), ex.getMessage()));
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiErrorResponse> handleForbidden(ForbiddenException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiErrorResponse.of("FORBIDDEN", ex.getMessage()));
    }

    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<ApiErrorResponse> handleTooMany(TooManyRequestsException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(ApiErrorResponse.of("TOO_MANY_REQUESTS", ex.getMessage()));
    }

    /**
     * The AI provider could not be reached.
     *
     * <p>503 with its own code, not the generic 500. The distinction matters to
     * the person on the other end: 500 means "MindSpace is broken", while this
     * means "the assistant is unavailable, everything else still works". The
     * chat screen shows it as a message in the thread with a retry button
     * rather than an error page.
     *
     * <p>Logged at WARN rather than ERROR because a third party having a bad
     * minute is not a bug in this application, and paging somebody about it
     * would train them to ignore the alerts.
     */
    @ExceptionHandler(AiUnavailableException.class)
    public ResponseEntity<ApiErrorResponse> handleAiUnavailable(AiUnavailableException ex) {
        log.warn("AI provider unavailable: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiErrorResponse.of("AI_UNAVAILABLE", ex.getMessage()));
    }

    /** Bean Validation failures on a request body, collected field by field. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(error.getField(), error.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(ApiErrorResponse.validation(fieldErrors));
    }

    /**
     * A request body Jackson could not turn into the expected object.
     *
     * <p>Covers malformed JSON, a string where a number was expected, and -
     * most usefully - a value outside an enum, such as a theme name this
     * build does not have.
     *
     * <p>WHY THIS HANDLER EXISTS
     * Without it these fell through to the catch-all and came back as 500
     * INTERNAL_ERROR with an opaque reference id. That is wrong twice over:
     * the caller sent something invalid so it is a 400, and the actual
     * problem - "NEON_CHAOS is not one of the six themes" - was buried in a
     * server log the caller cannot read. Somebody integrating against this
     * API would have reported a server outage.
     *
     * <p>WHAT IS AND IS NOT ECHOED BACK
     * For an unknown enum value the accepted values are listed, because that
     * is the fastest possible answer to what went wrong and the set is public
     * knowledge anyway. For anything else the message is generic, because
     * Jackson's parse errors quote the offending input, and echoing a request
     * body back into a response is how a bad value ends up in a log or on a
     * screen it should not reach.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableBody(HttpMessageNotReadableException ex) {

        Throwable cause = ex.getCause();

        if (cause instanceof InvalidFormatException invalidFormat
                && invalidFormat.getTargetType() != null
                && invalidFormat.getTargetType().isEnum()) {

            String field = fieldNameFrom(invalidFormat);
            String accepted = Arrays.stream(invalidFormat.getTargetType().getEnumConstants())
                    .map(String::valueOf)
                    .collect(Collectors.joining(", "));

            log.info("Rejected an unknown value for {}. Accepted values: {}", field, accepted);

            return ResponseEntity.badRequest().body(ApiErrorResponse.validation(
                    Map.of(field, "That isn't one of the accepted values. Expected one of: "
                            + accepted + ".")));
        }

        log.info("Rejected an unreadable request body: {}", ex.getMessage());

        return ResponseEntity.badRequest().body(ApiErrorResponse.of(
                "MALFORMED_REQUEST",
                "We couldn't read that request. Please check the format and try again."));
    }

    /**
     * The name of the field Jackson choked on, for the fieldErrors map.
     *
     * <p>Jackson reports a path rather than a name, so this takes the last
     * segment: for {@code settings.theme} it returns {@code theme}, which is
     * what a client form needs to highlight the right input.
     */
    private String fieldNameFrom(InvalidFormatException invalidFormat) {
        List<JsonMappingException.Reference> path = invalidFormat.getPath();
        if (path.isEmpty()) {
            return "body";
        }
        String name = path.get(path.size() - 1).getFieldName();
        return name == null ? "body" : name;
    }

    /**
     * Spring Security's own denial, raised by a failed @PreAuthorize check.
     * Deliberately vague: we do not tell the caller which permission they were
     * missing, because that maps out the permission model for an attacker.
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiErrorResponse.of("FORBIDDEN", "You do not have access to this."));
    }

    /**
     * A URL that matches no endpoint.
     *
     * <p>Needed because Spring treats an unmatched request as a missing static
     * file, and without this the catch-all at the bottom of this class turned
     * every mistyped URL into a 500 with a logged stack trace. That is wrong
     * twice over: the caller is told the server broke when the caller made the
     * mistake, and real failures get buried under noise from bots probing for
     * /wp-login.php. A 404 is the honest answer and is not worth logging.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNoResource(NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiErrorResponse.of(
                "NOT_FOUND", "That endpoint does not exist."));
    }

    /**
     * A wrong email or password.
     *
     * <p>Separate from the catch-all below because the two mean different
     * things to the person looking at the screen. This one means "check what
     * you typed"; the catch-all means "your session ran out". Sending the same
     * code for both left the sign-in form unable to tell them apart.
     *
     * <p>The message stays deliberately vague and identical whether the email
     * exists or not. Confirming that an address is registered here would reveal
     * that someone uses a mental health service, which is exactly the kind of
     * thing this platform must not leak.
     */
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiErrorResponse> handleBadCredentials(BadCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiErrorResponse.of(
                "INVALID_CREDENTIALS",
                "Those details didn't match an account."));
    }

    /**
     * The account is locked after too many failed attempts, or suspended.
     *
     * <p>This is the one authentication failure where we pass the original
     * message straight through. Those messages are written by us in
     * {@code AuthService} and are safe to show; they also tell the user
     * something they need to know and cannot guess ("try again in a few
     * minutes" versus "contact support").
     *
     * <p>403 rather than 401 on purpose. A 401 invites the client to retry with
     * credentials, but while an account is locked no password will work, so
     * retrying is exactly the wrong response.
     */
    @ExceptionHandler(LockedException.class)
    public ResponseEntity<ApiErrorResponse> handleLocked(LockedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiErrorResponse.of("ACCOUNT_LOCKED", ex.getMessage()));
    }

    /**
     * Any other authentication failure, most often a missing or expired access
     * token on a protected endpoint.
     */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthentication(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiErrorResponse.of("UNAUTHENTICATED", "Please sign in and try again."));
    }

    /**
     * A database constraint refused the write.
     *
     * <p>This is where the safety nets in the schema surface. We translate the
     * two we expect into friendly messages and treat anything else as a generic
     * conflict, because a constraint name is an internal detail.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex) {
        String detail = ex.getMostSpecificCause().getMessage();
        String constraintText = detail == null ? "" : detail;

        if (constraintText.contains("appointments_no_overlap")) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiErrorResponse.of(
                    "SLOT_TAKEN",
                    "That time was just booked by someone else. Please pick another slot."));
        }
        if (constraintText.contains("mood_entries_one_per_day")) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiErrorResponse.of(
                    "MOOD_ALREADY_LOGGED",
                    "You've already logged your mood today. You can edit today's entry instead."));
        }

        log.warn("Unmapped data integrity violation", ex);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiErrorResponse.of(
                "CONFLICT", "That change clashed with existing data. Please try again."));
    }

    /**
     * The catch-all. Logs the full detail for us, returns almost nothing to the
     * caller.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        String reference = java.util.UUID.randomUUID().toString();
        log.error("Unexpected error [ref={}] on {} {}", reference, request.getMethod(), request.getRequestURI(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ApiErrorResponse.of(
                "INTERNAL_ERROR",
                "Something went wrong on our side. Reference: " + reference));
    }
}
