package com.mindspace.users;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * The link between a user and a role.
 *
 * <p>This is a real entity rather than a plain {@code @ManyToMany} because the
 * link carries information of its own: who granted the role and when. That
 * matters - a surprise SUPER_ADMIN should always be traceable to a person.
 */
@Entity
@Table(name = "user_roles")
@Getter
@Setter
@NoArgsConstructor
public class UserRole {

    @EmbeddedId
    private UserRoleId id;

    /** Null only for the seeded bootstrap admin, which nobody granted. */
    private UUID grantedByUserId;

    @Column(nullable = false)
    private Instant grantedAt = Instant.now();

    public UserRole(UUID userId, UUID roleId, UUID grantedByUserId) {
        this.id = new UserRoleId(userId, roleId);
        this.grantedByUserId = grantedByUserId;
    }

    /** Composite primary key: one row per user/role pair. */
    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class UserRoleId implements Serializable {
        private UUID userId;
        private UUID roleId;
    }
}
