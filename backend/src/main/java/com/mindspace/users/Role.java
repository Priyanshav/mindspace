package com.mindspace.users;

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
 * A named bundle of permissions, e.g. MODERATOR.
 *
 * <p>Notice this entity has no mapping to its permissions. That is deliberate.
 * The only question the application ever asks is "what permission codes does
 * this user have?", which {@code UserRoleRepository} answers with one small SQL
 * query. Mapping a Role-to-Permission collection here would add a lazy
 * association, and a chance of an N+1 query, to solve a problem we do not have.
 */
@Entity
@Table(name = "roles")
@Getter
@Setter
@NoArgsConstructor
public class Role {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    private String description;

    /** System roles are seeded and must not be deleted by an admin. */
    @Column(nullable = false)
    private boolean isSystem = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
