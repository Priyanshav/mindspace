package com.mindspace.notifications;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * One in-app notification.
 *
 * <p><b>The body is written to be safe to read on a lock screen.</b> That
 * constraint decides what these rows may contain. "Dr Okafor confirmed your
 * appointment" is fine. "Your mood has been low for five days" is not, however
 * kindly meant, because notifications appear on shared and borrowed phones and
 * a mental health app should never out somebody to whoever glances at their
 * screen. The rule is enforced by review of the call sites, since no schema can
 * enforce tact.
 *
 * <p>{@code linkUrl} is a relative path so the same row works in local,
 * staging and production.
 */
@Entity
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor
public class Notification {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 50)
    private String type;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 600)
    private String body;

    @Column(length = 300)
    private String linkUrl;

    private Instant readAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
