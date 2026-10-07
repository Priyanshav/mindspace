package com.mindspace.psychiatrists;

import com.mindspace.common.audit.AuditActions;
import com.mindspace.common.audit.AuditLogWriter;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.security.RoleCodes;
import com.mindspace.users.Role;
import com.mindspace.users.RoleRepository;
import com.mindspace.users.UserRole;
import com.mindspace.users.UserRoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * Swaps a practitioner's role when their application is approved.
 *
 * <p>Its own class because approving an application changes two things that are
 * easy to get out of step: the profile's verification status, and the account's
 * role. The status is what patients see; the role is what actually decides what
 * the practitioner can do. Keeping the role change in one named method means
 * there is one place to check that both happen.
 *
 * <p>The old PSYCHIATRIST_PENDING role is removed rather than left alongside
 * the new one. Permissions are the union of every role a user holds, so leaving
 * both would be harmless today - but a future permission added to the pending
 * role would silently apply to verified practitioners too.
 */
@Service
public class PractitionerRoleUpdater {

    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final AuditLogWriter auditLogWriter;

    public PractitionerRoleUpdater(RoleRepository roleRepository,
                                   UserRoleRepository userRoleRepository,
                                   AuditLogWriter auditLogWriter) {
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
        this.auditLogWriter = auditLogWriter;
    }

    /** Replaces PSYCHIATRIST_PENDING with PSYCHIATRIST_VERIFIED. */
    @Transactional
    public void promoteToVerified(UUID practitionerUserId, UUID grantedByUserId) {

        Role verifiedRole = roleRepository.findByCode(RoleCodes.PSYCHIATRIST_VERIFIED)
                .orElseThrow(() -> new NotFoundException(
                        "The PSYCHIATRIST_VERIFIED role is missing from the database."));

        Role pendingRole = roleRepository.findByCode(RoleCodes.PSYCHIATRIST_PENDING)
                .orElseThrow(() -> new NotFoundException(
                        "The PSYCHIATRIST_PENDING role is missing from the database."));

        // Idempotent: approving twice must not create a duplicate row and hit
        // the primary key.
        boolean alreadyVerified = userRoleRepository
                .existsByIdUserIdAndIdRoleId(practitionerUserId, verifiedRole.getId());

        if (!alreadyVerified) {
            userRoleRepository.save(
                    new UserRole(practitionerUserId, verifiedRole.getId(), grantedByUserId));
        }

        userRoleRepository.deleteByIdUserIdAndIdRoleId(practitionerUserId, pendingRole.getId());

        auditLogWriter.record(grantedByUserId, AuditActions.ROLE_ASSIGNED,
                "USER", practitionerUserId,
                "Approved practitioner promoted to PSYCHIATRIST_VERIFIED",
                Map.of("from", RoleCodes.PSYCHIATRIST_PENDING,
                        "to", RoleCodes.PSYCHIATRIST_VERIFIED),
                null);
    }
}
