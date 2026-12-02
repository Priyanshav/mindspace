package com.mindspace.social;

import com.mindspace.security.AuthenticatedUser;
import com.mindspace.security.Permissions;
import com.mindspace.social.dto.CommentResponse;
import com.mindspace.social.dto.CreateCommentRequest;
import com.mindspace.common.dto.StatusResponse;
import com.mindspace.social.dto.CreatePostRequest;
import com.mindspace.social.dto.FollowToggleResponse;
import com.mindspace.social.dto.LikeToggleResponse;
import com.mindspace.social.dto.SaveToggleResponse;
import com.mindspace.social.dto.FeedPage;
import com.mindspace.social.dto.PostResponse;
import com.mindspace.social.dto.ReportRequest;
import com.mindspace.social.dto.UserProfileResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * The community feed endpoints.
 *
 * <p>Two of these are reachable without signing in - the public feed and a
 * public profile - and both are listed explicitly in {@code SecurityConfig}.
 * Everything else needs a token.
 *
 * <p>Where a guest may call an endpoint, the principal can be null, so those
 * methods use a small helper rather than {@code caller.id()} directly. Calling
 * {@code .id()} on a null principal is the mistake this guards against, and it
 * would only show up when a logged-out visitor hit the page.
 */
@RestController
@Tag(name = "Community feed")
public class SocialController {

    private final SocialService socialService;

    public SocialController(SocialService socialService) {
        this.socialService = socialService;
    }

    // -----------------------------------------------------------------------
    // Feeds
    // -----------------------------------------------------------------------

    @GetMapping("/api/feed/public")
    @Operation(summary = "The public feed",
            description = "Public posts only. Readable without signing in.")
    public ResponseEntity<FeedPage> publicFeed(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @RequestParam(defaultValue = "0") int page) {
        return ResponseEntity.ok(socialService.publicFeed(page, caller == null ? null : caller.id()));
    }

    @GetMapping("/api/feed")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "My feed",
            description = "My own posts plus posts from people I follow.")
    public ResponseEntity<FeedPage> myFeed(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @RequestParam(defaultValue = "0") int page) {
        return ResponseEntity.ok(socialService.followingFeed(caller.id(), page));
    }

    @GetMapping("/api/feed/saved")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Posts I have saved")
    public ResponseEntity<FeedPage> saved(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @RequestParam(defaultValue = "0") int page) {
        return ResponseEntity.ok(socialService.savedPosts(caller.id(), page));
    }

    // -----------------------------------------------------------------------
    // Posts
    // -----------------------------------------------------------------------

    @PostMapping("/api/posts")
    @PreAuthorize("hasAuthority('" + Permissions.POST_CREATE + "')")
    @Operation(summary = "Write a post",
            description = "Text, images, or both. Text is checked for crisis language; "
                    + "a match flags the post for review but never blocks it.")
    public ResponseEntity<PostResponse> create(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody CreatePostRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(socialService.createPost(caller.id(), request));
    }

    @GetMapping("/api/posts/{postId}")
    @Operation(summary = "One post")
    public ResponseEntity<PostResponse> one(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID postId) {
        return ResponseEntity.ok(socialService.singlePost(postId, callerIdOrNull(caller)));
    }

    @DeleteMapping("/api/posts/{postId}")
    @PreAuthorize("hasAuthority('" + Permissions.POST_DELETE_OWN + "')")
    @Operation(summary = "Delete my post")
    public ResponseEntity<StatusResponse> delete(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID postId) {

        socialService.deleteOwnPost(caller.id(), postId);
        return ResponseEntity.ok(new StatusResponse("POST_DELETED"));
    }

    // -----------------------------------------------------------------------
    // Reacting
    // -----------------------------------------------------------------------

    @PostMapping("/api/posts/{postId}/like")
    @PreAuthorize("hasAuthority('" + Permissions.LIKE_TOGGLE + "')")
    @Operation(summary = "Like or unlike a post",
            description = "A toggle, so a double tap is harmless.")
    public ResponseEntity<LikeToggleResponse> like(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID postId) {
        return ResponseEntity.ok(socialService.toggleLike(caller.id(), postId));
    }

    @PostMapping("/api/posts/{postId}/save")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Save or unsave a post")
    public ResponseEntity<SaveToggleResponse> save(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID postId) {
        return ResponseEntity.ok(socialService.toggleSave(caller.id(), postId));
    }

    // -----------------------------------------------------------------------
    // Comments
    // -----------------------------------------------------------------------

    @GetMapping("/api/posts/{postId}/comments")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "A post's comments")
    public ResponseEntity<List<CommentResponse>> comments(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID postId) {
        return ResponseEntity.ok(socialService.commentsFor(postId, caller.id()));
    }

    @PostMapping("/api/posts/{postId}/comments")
    @PreAuthorize("hasAuthority('" + Permissions.COMMENT_CREATE + "')")
    @Operation(summary = "Reply to a post")
    public ResponseEntity<CommentResponse> comment(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID postId,
            @Valid @RequestBody CreateCommentRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(socialService.addComment(caller.id(), postId, request));
    }

    @DeleteMapping("/api/comments/{commentId}")
    @PreAuthorize("hasAuthority('" + Permissions.COMMENT_DELETE_OWN + "')")
    @Operation(summary = "Delete a comment",
            description = "Allowed for the comment's author, and for the author of the post "
                    + "it sits under.")
    public ResponseEntity<StatusResponse> deleteComment(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID commentId) {

        socialService.deleteComment(caller.id(), commentId);
        return ResponseEntity.ok(new StatusResponse("COMMENT_DELETED"));
    }

    // -----------------------------------------------------------------------
    // People
    // -----------------------------------------------------------------------

    @GetMapping("/api/users/{username}")
    @Operation(summary = "Someone's profile")
    public ResponseEntity<UserProfileResponse> profile(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable String username) {
        return ResponseEntity.ok(socialService.profileFor(username, callerIdOrNull(caller)));
    }

    @GetMapping("/api/users/{username}/posts")
    @Operation(summary = "Someone's posts")
    public ResponseEntity<FeedPage> userPosts(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable String username,
            @RequestParam(defaultValue = "0") int page) {

        UserProfileResponse profile = socialService.profileFor(username, callerIdOrNull(caller));
        return ResponseEntity.ok(
                socialService.postsByAuthor(profile.userId(), callerIdOrNull(caller), page));
    }

    @PostMapping("/api/users/{userId}/follow")
    @PreAuthorize("hasAuthority('" + Permissions.FOLLOW_TOGGLE + "')")
    @Operation(summary = "Follow or unfollow someone")
    public ResponseEntity<FollowToggleResponse> follow(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID userId) {
        return ResponseEntity.ok(socialService.toggleFollow(caller.id(), userId));
    }

    // -----------------------------------------------------------------------
    // Reporting
    // -----------------------------------------------------------------------

    @PostMapping("/api/posts/{postId}/report")
    @PreAuthorize("hasAuthority('" + Permissions.REPORT_CREATE + "')")
    @Operation(summary = "Report a post")
    public ResponseEntity<StatusResponse> reportPost(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID postId,
            @Valid @RequestBody ReportRequest request) {

        return ResponseEntity.ok(
                socialService.reportContent(caller.id(), "POST", postId, request));
    }

    @PostMapping("/api/comments/{commentId}/report")
    @PreAuthorize("hasAuthority('" + Permissions.REPORT_CREATE + "')")
    @Operation(summary = "Report a comment")
    public ResponseEntity<StatusResponse> reportComment(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID commentId,
            @Valid @RequestBody ReportRequest request) {

        return ResponseEntity.ok(
                socialService.reportContent(caller.id(), "COMMENT", commentId, request));
    }

    /**
     * The caller's id, or null when nobody is signed in.
     *
     * <p>Exists so the guest-readable endpoints above cannot accidentally
     * dereference a null principal. Spring passes null rather than an anonymous
     * object for {@code @AuthenticationPrincipal} on a permitted-all route.
     */
    private UUID callerIdOrNull(AuthenticatedUser caller) {
        return caller == null ? null : caller.id();
    }
}
