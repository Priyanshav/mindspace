package com.mindspace.support;

import java.util.List;

/**
 * The support page's data.
 *
 * @param emergencyNotice   the line shown above everything else, telling people
 *                          to call their local emergency number if someone is
 *                          in immediate danger
 * @param resources         helplines for the requested country, then the
 *                          international ones
 * @param countriesCovered  every country code we have local entries for, so the
 *                          page can offer a picker
 * @param disclaimer        what MindSpace is and is not
 */
public record CrisisResourcesResponse(
        String emergencyNotice,
        List<CrisisResource> resources,
        List<String> countriesCovered,
        String disclaimer
) {
}
