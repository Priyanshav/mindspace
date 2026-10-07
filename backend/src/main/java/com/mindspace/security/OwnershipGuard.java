package com.mindspace.security;

import com.mindspace.common.error.ForbiddenException;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Row-level ownership checks.
 *
 * <p>This class exists because a permission and an ownership check answer two
 * different questions, and confusing them is how data leaks between users.
 *
 * <pre>
 *   "appointment:write:own"  -> may this ROLE book appointments at all?
 *   requireSameUser(...)     -> is THIS appointment actually theirs?
 * </pre>
 *
 * <p>Spring Security only answers the first. Without the second, any signed-in
 * patient could cancel any other patient's appointment by guessing an id,
 * because they genuinely do hold the permission to cancel appointments.
 *
 * <p>Both checks are required on every endpoint that touches a specific record.
 * The methods here throw rather than return a boolean, so that forgetting to
 * check the result is not a possible mistake.
 */
@Component
public class OwnershipGuard {

    /**
     * Passes only if the record belongs to the caller.
     *
     * <p>A SUPER_ADMIN override is deliberately NOT built in here. Some
     * resources - clinical notes, private mood entries - must not be readable by
     * an administrator at all, and a blanket override in this method would
     * quietly undo that. Where an admin genuinely should be able to act on
     * someone else's record, the endpoint requires an explicit admin permission
     * instead.
     */
    public void requireSameUser(AuthenticatedUser caller, UUID ownerUserId) {
        if (caller == null || !caller.id().equals(ownerUserId)) {
            throw new ForbiddenException("This isn't yours to change.");
        }
    }

    /** Passes if the caller owns the record OR holds an overriding permission. */
    public void requireSameUserOrPermission(AuthenticatedUser caller,
                                            UUID ownerUserId,
                                            String overridePermission) {
        if (caller == null) {
            throw new ForbiddenException("Please sign in and try again.");
        }
        boolean isOwner = caller.id().equals(ownerUserId);
        if (!isOwner && !caller.hasPermission(overridePermission)) {
            throw new ForbiddenException("You do not have access to this.");
        }
    }
}
