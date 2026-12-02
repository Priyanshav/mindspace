package com.mindspace.users;

import com.mindspace.auth.AuthService;
import com.mindspace.auth.RefreshTokenRepository;
import com.mindspace.auth.dto.CurrentUserResponse;
import com.mindspace.common.audit.AuditActions;
import com.mindspace.common.audit.AuditLogWriter;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.media.MediaService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserProfileService {

    private final UserRepository userRepository;
    private final MediaService mediaService;
    private final AuthService authService;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditLogWriter auditLogWriter;
    private final JdbcTemplate jdbcTemplate;

    /**
     * Attaches an uploaded image asset as the caller's profile photo.
     */
    @Transactional
    public CurrentUserResponse updateAvatar(UUID userId, UUID mediaAssetId) {
        mediaService.requireOwnedImageAsset(userId, mediaAssetId);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Account not found."));
        user.setAvatarMediaId(mediaAssetId);
        userRepository.save(user);

        return authService.currentUser(userId);
    }

    /**
     * Removes the caller's profile photo so their initials are shown instead.
     */
    @Transactional
    public CurrentUserResponse removeAvatar(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Account not found."));
        user.setAvatarMediaId(null);
        userRepository.save(user);

        return authService.currentUser(userId);
    }

    /**
     * Soft-deletes and anonymizes the caller's account while removing private
     * health data (mood entries, chatbot threads) and authored posts/comments.
     */
    @Transactional
    public void deleteOwnAccount(UUID userId, String password) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Account not found."));

        if (user.getStatus() == UserStatus.DELETED || user.getDeletedAt() != null) {
            throw new NotFoundException("Account not found.");
        }

        if (user.getPasswordHash() != null) {
            if (password == null || password.isBlank()
                    || !passwordEncoder.matches(password, user.getPasswordHash())) {
                throw new BadCredentialsException(
                        "Please enter your current password to delete your account.");
            }
        }

        Instant now = Instant.now();
        refreshTokenRepository.revokeAllForUser(userId, now);

        jdbcTemplate.update("DELETE FROM mood_entries WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM mood_share_grants WHERE patient_user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM chat_conversations WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM posts WHERE author_user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM comments WHERE author_user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM notifications WHERE user_id = ?", userId);
        jdbcTemplate.update("""
                UPDATE subscriptions
                SET status = 'CANCELED', cancel_at_period_end = false
                WHERE user_id = ? AND status IN ('TRIALING', 'ACTIVE', 'PAST_DUE')
                """, userId);
        jdbcTemplate.update("""
                UPDATE psychiatrist_profiles
                SET accepting_new_patients = false, verification_status = 'WITHDRAWN'
                WHERE user_id = ?
                """, userId);

        String shortId = userId.toString().replace("-", "").substring(0, 20);
        user.setEmail("deleted+" + userId + "@deleted.local");
        user.setUsername("deleted_" + shortId);
        user.setDisplayName("Deleted user");
        user.setBio(null);
        user.setPasswordHash(null);
        user.setAvatarMediaId(null);
        user.setStatus(UserStatus.DELETED);
        user.setDeletedAt(now);
        userRepository.save(user);

        auditLogWriter.record(userId, AuditActions.USER_DELETED, "USER", userId);
    }
}
