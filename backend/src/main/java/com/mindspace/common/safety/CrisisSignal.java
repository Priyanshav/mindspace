package com.mindspace.common.safety;

import java.util.List;

/**
 * The result of checking a piece of text for signs of crisis.
 *
 * @param level          how serious the match looked
 * @param matchedPhrases the phrases that matched, for the moderator's context
 */
public record CrisisSignal(CrisisLevel level, List<String> matchedPhrases) {

    public static CrisisSignal none() {
        return new CrisisSignal(CrisisLevel.NONE, List.of());
    }

    public boolean isConcerning() {
        return level != CrisisLevel.NONE;
    }
}
