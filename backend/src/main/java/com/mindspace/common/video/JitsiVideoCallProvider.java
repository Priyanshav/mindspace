package com.mindspace.common.video;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

/**
 * Video rooms on a Jitsi Meet server.
 *
 * <h2>The security property this relies on, stated plainly</h2>
 *
 * <p>A public Jitsi room is protected only by the difficulty of guessing its
 * name. There is no access control: anyone who has the name can walk in. So the
 * name has to be unguessable, and that is the single job of the random suffix
 * below.
 *
 * <p>The room name deliberately does <b>not</b> contain the appointment id.
 * Appointment ids appear in URLs and get shared; a room name derived from one
 * would be derivable by anyone who ever saw a link. It also contains no names,
 * dates or any other detail, because a room name is visible to anyone in the
 * call and often ends up in a screenshot.
 *
 * <p><b>This is not good enough for real clinical sessions.</b> 128 bits of
 * randomness stops guessing, but it does not stop a leaked link, and the
 * public instance is a shared server with no agreement covering health data.
 * Before real patients use this, either self-host Jitsi with JWT room
 * authentication, or move to a provider that offers per-participant tokens and
 * will sign a data processing agreement. DEPLOYMENT.md says the same thing in
 * the launch checklist.
 */
@Component
public class JitsiVideoCallProvider implements VideoCallProvider {

    /**
     * Cryptographically strong randomness.
     *
     * <p>{@link SecureRandom}, not {@code Random}. {@code Random} is a
     * predictable sequence from a 48-bit seed: given a couple of outputs, the
     * rest can be computed. For a value whose only protection is being
     * unguessable, that would make the protection nominal.
     */
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /** 16 bytes = 128 bits of randomness. */
    private static final int RANDOM_BYTES = 16;

    private final String baseUrl;
    private final String roomPrefix;

    public JitsiVideoCallProvider(
            @Value("${mindspace.video.jitsi-base-url:https://meet.jit.si}") String baseUrl,
            @Value("${mindspace.video.room-prefix:mindspace}") String roomPrefix) {
        this.baseUrl = stripTrailingSlash(baseUrl);
        this.roomPrefix = roomPrefix;
    }

    @Override
    public String createRoomFor(UUID appointmentId) {
        byte[] randomBytes = new byte[RANDOM_BYTES];
        SECURE_RANDOM.nextBytes(randomBytes);

        // URL-safe base64 with the "=" padding removed, so the name can go
        // straight into a path segment without escaping.
        String randomPart = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        return roomPrefix + "-" + randomPart;
    }

    @Override
    public String joinUrlFor(String roomName) {
        return baseUrl + "/" + roomName;
    }

    @Override
    public String providerName() {
        return "Jitsi Meet (" + baseUrl + ")";
    }

    private String stripTrailingSlash(String url) {
        if (url.endsWith("/")) {
            return url.substring(0, url.length() - 1);
        }
        return url;
    }
}
