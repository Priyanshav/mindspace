package com.mindspace.support;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/**
 * The crisis support endpoint.
 *
 * <h2>The one endpoint in this API that must never fail</h2>
 *
 * <p>Everything about this controller is shaped by that sentence.
 *
 * <ul>
 *   <li><b>It requires no authentication.</b> Listed as {@code permitAll} in
 *       {@link com.mindspace.security.SecurityConfig}. Somebody whose session
 *       has expired, or who never signed up, or who was suspended for abuse,
 *       still gets the helpline numbers. Gating crisis information behind a
 *       login screen would be indefensible.</li>
 *   <li><b>It touches no database, no cache and no third party.</b> The data
 *       comes from constants in the running process, so this route cannot be
 *       taken down by a slow query or a Redis restart. See
 *       {@link CrisisResources} for the full reasoning.</li>
 *   <li><b>It is cacheable.</b> A long cache header means a browser that has
 *       loaded this page once can show it again with no network at all, which
 *       covers a phone with one bar of signal.</li>
 *   <li><b>It is not rate limited.</b> Deliberately. Every other endpoint on
 *       this platform can be throttled; refusing to hand somebody a phone
 *       number because they refreshed too often is not a trade this product
 *       makes.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/support")
@Tag(name = "Crisis support")
public class SupportController {

    /**
     * Shown above the list, always, whatever country was asked for.
     *
     * <p>First because it is the only advice that is right everywhere. A
     * helpline is the correct answer for somebody struggling; it is the wrong
     * answer for somebody who has already taken something.
     */
    private static final String EMERGENCY_NOTICE =
            "If you or someone else is in immediate danger, please call your local "
                    + "emergency number now - 112 across Europe and much of the world, "
                    + "911 in the US and Canada, 999 in the UK, 112 or 108 in India. "
                    + "Emergency services can help faster than anything on this page.";

    /**
     * The honest description of what this product is.
     *
     * <p>Included in the API response rather than only in the frontend so that
     * it cannot be dropped by a redesign, and so that any other client built
     * against this API gets it too.
     */
    private static final String DISCLAIMER =
            "MindSpace is not an emergency service and its assistant is not a crisis "
                    + "counsellor. The services listed here are independent of MindSpace. "
                    + "We list them because they are staffed by trained people, which we "
                    + "are not.";

    /**
     * How long a client may cache this.
     *
     * <p>Six hours. Long enough to be useful offline, short enough that a
     * corrected number reaches people the same day.
     */
    private static final Duration CACHE_FOR = Duration.ofHours(6);

    @GetMapping("/resources")
    @Operation(summary = "Crisis helplines",
            description = "Public. Requires no account and touches no database. "
                    + "Pass an ISO country code to get local services first; "
                    + "international services are always included.")
    public ResponseEntity<CrisisResourcesResponse> resources(
            @RequestParam(required = false) String country) {

        CrisisResourcesResponse body = new CrisisResourcesResponse(
                EMERGENCY_NOTICE,
                CrisisResources.forCountry(country),
                CrisisResources.countriesCovered(),
                DISCLAIMER);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(CACHE_FOR).cachePublic())
                .body(body);
    }
}
