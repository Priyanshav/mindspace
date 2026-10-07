package com.mindspace.moderation.dto;

/**
 * The numbers on the moderator dashboard.
 *
 * @param openFlags               unresolved flags
 * @param openReports             reports nobody has answered
 * @param unreviewedSafetyEvents  crisis signals nobody has looked at
 */
public record ModerationStatsResponse(
        long openFlags,
        long openReports,
        long unreviewedSafetyEvents
) {
}
