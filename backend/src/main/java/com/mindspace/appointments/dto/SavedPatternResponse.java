package com.mindspace.appointments.dto;

/**
 * Confirmation that a practitioner's weekly working pattern was replaced.
 *
 * @param status     always {@code PATTERN_SAVED}
 * @param rulesSaved how many rules the pattern now contains. Worth returning:
 *                   this endpoint REPLACES the pattern rather than adding to
 *                   it, so a client that sent five rules and gets back one has
 *                   found a real problem, and a count is the cheapest way to
 *                   notice.
 */
public record SavedPatternResponse(String status, int rulesSaved) {
}
