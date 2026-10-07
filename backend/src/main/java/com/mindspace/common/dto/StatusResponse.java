package com.mindspace.common.dto;

/**
 * The body returned by endpoints that only need to acknowledge that something
 * happened: sign-out, email verification, "password updated".
 *
 * <p>Why this exists at all, when {@code Map.of("status", "SIGNED_OUT")} is
 * one line shorter: an ad-hoc map is invisible to every tool we have. The
 * frontend's types.ts is generated from these records
 * (scripts/parse-java-dtos.py), and a map generates nothing, so the client
 * ends up typed as {@code Record<string, string>} - which means TypeScript
 * will happily accept {@code result.statsu} and every other typo.
 *
 * <p>We have already been bitten four times in this project by a string key
 * that existed in one place and not another: the plan feature keys, the
 * storage config keys, the permission strings, and the theme names. One of
 * those would have charged paying customers the free tier's limits. A record
 * turns that class of mistake into a compile error.
 *
 * @param status a short, stable, machine-readable constant such as
 *               {@code SIGNED_OUT}. Deliberately not a human sentence: the
 *               client decides what to show the user, and a wording change
 *               should never break a client that switches on this value.
 */
public record StatusResponse(String status) {
}
