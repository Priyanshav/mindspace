package com.mindspace.users;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface UserRoleRepository extends JpaRepository<UserRole, UserRole.UserRoleId> {

    /**
     * Expands a user's roles into the flat list of permission codes they hold.
     *
     * <p>This is the single most important query in the authorization model. It
     * runs once when an access token is minted, and the resulting list is
     * embedded in the token so that later requests need no database lookup at
     * all.
     *
     * <p>Written as plain SQL on purpose. The three-table join is easier to read
     * and reason about here than the equivalent JPQL with entity associations
     * would be, and we only want the codes - not hydrated Permission objects.
     */
    @Query(value = """
            SELECT DISTINCT p.code
            FROM user_roles ur
            JOIN role_permissions rp ON rp.role_id = ur.role_id
            JOIN permissions p ON p.id = rp.permission_id
            WHERE ur.user_id = :userId
            ORDER BY p.code
            """, nativeQuery = true)
    List<String> findPermissionCodesByUserId(@Param("userId") UUID userId);

    /** The role codes themselves, used for display and for coarse checks. */
    @Query(value = """
            SELECT r.code
            FROM user_roles ur
            JOIN roles r ON r.id = ur.role_id
            WHERE ur.user_id = :userId
            ORDER BY r.code
            """, nativeQuery = true)
    List<String> findRoleCodesByUserId(@Param("userId") UUID userId);

    /**
     * Whether a user already holds a role.
     *
     * <p>Used to make granting a role idempotent. Without it, approving the
     * same practitioner twice would try to insert a duplicate primary key and
     * fail with a database error, when the correct behaviour is "they already
     * have it, nothing to do".
     */
    boolean existsByIdUserIdAndIdRoleId(UUID userId, UUID roleId);

    /**
     * Removes one role from one user.
     *
     * <p>The {@code IdUserId} in these method names is not a typo. The primary
     * key is an embedded object called {@code id}, so Spring Data needs the
     * path through it: {@code id.userId}, written as {@code IdUserId}.
     */
    void deleteByIdUserIdAndIdRoleId(UUID userId, UUID roleId);

    /** Everyone holding a given role, for the admin screens. */
    List<UserRole> findByIdRoleId(UUID roleId);
}
