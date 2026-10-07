package com.mindspace.common.video;

import java.util.UUID;

/**
 * How a session gets a video room.
 *
 * <p>This is an interface with one implementation, which normally deserves
 * suspicion. It exists because the video provider is the part of this product
 * most likely to be replaced: the launch choice is Jitsi's public service,
 * which is free and needs no account, but it is not something to run real
 * clinical sessions on for long - the rooms are only as private as their names,
 * and the servers are shared.
 *
 * <p>Keeping room creation behind this interface means moving to Daily, Twilio,
 * Zoom, or a self-hosted Jitsi is a new class and a configuration change,
 * rather than an edit to the appointment booking code.
 *
 * <p>See DEPLOYMENT.md for what has to change before real sessions run on this.
 */
public interface VideoCallProvider {

    /**
     * Creates or names the room for one appointment.
     *
     * @param appointmentId the appointment the room belongs to
     * @return a room name safe to put in a URL
     */
    String createRoomFor(UUID appointmentId);

    /** The full URL a participant opens. */
    String joinUrlFor(String roomName);

    /** Shown in the admin panel so it is obvious which provider is live. */
    String providerName();
}
