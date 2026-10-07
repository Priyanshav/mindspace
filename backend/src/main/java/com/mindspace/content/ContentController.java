package com.mindspace.content;

import com.mindspace.content.dto.ContentItemResponse;
import com.mindspace.content.dto.FavouriteToggleResponse;
import com.mindspace.content.dto.ContentLibraryPage;
import com.mindspace.content.dto.CreateContentRequest;
import com.mindspace.content.dto.CreatePlaylistRequest;
import com.mindspace.content.dto.PlaylistResponse;
import com.mindspace.content.dto.ReviewContentRequest;
import com.mindspace.security.AuthenticatedUser;
import com.mindspace.security.Permissions;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * The video and music library.
 *
 * <p>{@code GET /api/content/published} is the only public endpoint here, and
 * it exists so the marketing site can show what is in the library without
 * making somebody sign up first. Everything else needs an account.
 *
 * <p>Note the two different upload routes. {@code POST /api/content} is a user
 * contributing something, which goes into review. {@code POST /api/content/official}
 * publishes immediately and needs
 * {@link Permissions#CONTENT_PUBLISH_OFFICIAL}. Two endpoints rather than one
 * with a flag, so the permission difference is visible in the routing table
 * rather than buried in a conditional.
 */
@RestController
@RequestMapping("/api/content")
@Tag(name = "Video and music library")
public class ContentController {

    private final ContentService contentService;

    public ContentController(ContentService contentService) {
        this.contentService = contentService;
    }

    // -----------------------------------------------------------------------
    // Browsing
    // -----------------------------------------------------------------------

    /**
     * The public library.
     *
     * <p>{@code caller} may be null here, because this endpoint is
     * {@code permitAll}. Everything downstream treats null as a guest, which
     * means no favourites are marked rather than an error.
     */
    @GetMapping("/published")
    @Operation(summary = "Browse the library",
            description = "Public. Filter by kind (VIDEO or AUDIO) and by tag.")
    public ResponseEntity<ContentLibraryPage> browse(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String tag,
            @RequestParam(defaultValue = "0") int page) {

        UUID viewerId = caller == null ? null : caller.id();
        return ResponseEntity.ok(contentService.browse(viewerId, kind, tag, page));
    }

    @GetMapping("/{contentItemId}")
    @PreAuthorize("hasAuthority('" + Permissions.CONTENT_READ_PUBLISHED + "')")
    @Operation(summary = "Open one item and get a playable URL",
            description = "Counts a view. The URL is signed and expires, so call this again "
                    + "if playback needs a fresh link.")
    public ResponseEntity<ContentItemResponse> open(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID contentItemId) {

        return ResponseEntity.ok(contentService.open(caller.id(), contentItemId));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAuthority('" + Permissions.CONTENT_UPLOAD_USER + "')")
    @Operation(summary = "The caller's own uploads, including items still in review")
    public ResponseEntity<List<ContentItemResponse>> myUploads(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(contentService.myUploads(caller.id()));
    }

    // -----------------------------------------------------------------------
    // Contributing
    // -----------------------------------------------------------------------

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.CONTENT_UPLOAD_USER + "')")
    @Operation(summary = "Submit a video or track to the library",
            description = "Goes into review; it is not live until an administrator approves "
                    + "it. Upload the file to /api/media first. Returns 409 "
                    + "PLAN_UPGRADE_REQUIRED or PLAN_LIMIT_REACHED.")
    public ResponseEntity<ContentItemResponse> submit(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody CreateContentRequest request) {

        ContentItemResponse created = contentService.uploadAsUser(caller.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/official")
    @PreAuthorize("hasAuthority('" + Permissions.CONTENT_PUBLISH_OFFICIAL + "')")
    @Operation(summary = "Publish official platform content, live immediately")
    public ResponseEntity<ContentItemResponse> publishOfficial(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody CreateContentRequest request) {

        ContentItemResponse created = contentService.publishAsOfficial(caller.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    // -----------------------------------------------------------------------
    // Review
    // -----------------------------------------------------------------------

    @GetMapping("/review-queue")
    @PreAuthorize("hasAuthority('" + Permissions.CONTENT_REVIEW_USER_UPLOADS + "')")
    @Operation(summary = "Uploads waiting for a decision, oldest first")
    public ResponseEntity<List<ContentItemResponse>> reviewQueue(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(contentService.awaitingReview(caller.id()));
    }

    @PostMapping("/{contentItemId}/review")
    @PreAuthorize("hasAuthority('" + Permissions.CONTENT_REVIEW_USER_UPLOADS + "')")
    @Operation(summary = "Approve or reject an upload",
            description = "The reason is required either way, so the library's contents can "
                    + "be audited later.")
    public ResponseEntity<ContentItemResponse> review(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID contentItemId,
            @Valid @RequestBody ReviewContentRequest request) {

        return ResponseEntity.ok(contentService.review(caller.id(), contentItemId, request));
    }

    // -----------------------------------------------------------------------
    // Favourites
    // -----------------------------------------------------------------------

    @PostMapping("/{contentItemId}/favourite")
    @PreAuthorize("hasAuthority('" + Permissions.CONTENT_READ_PUBLISHED + "')")
    @Operation(summary = "Save or unsave an item",
            description = "One endpoint that toggles, so a double tap cannot leave the "
                    + "heart out of step with the database.")
    public ResponseEntity<FavouriteToggleResponse> toggleFavourite(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID contentItemId) {

        boolean nowFavourited = contentService.toggleFavourite(caller.id(), contentItemId);
        return ResponseEntity.ok(new FavouriteToggleResponse(nowFavourited));
    }

    @GetMapping("/favourites")
    @PreAuthorize("hasAuthority('" + Permissions.CONTENT_READ_PUBLISHED + "')")
    @Operation(summary = "Everything the caller has saved")
    public ResponseEntity<List<ContentItemResponse>> favourites(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(contentService.favourites(caller.id()));
    }

    // -----------------------------------------------------------------------
    // Playlists
    // -----------------------------------------------------------------------

    @PostMapping("/playlists")
    @PreAuthorize("hasAuthority('" + Permissions.PLAYLIST_WRITE_OWN + "')")
    @Operation(summary = "Create a playlist",
            description = "Private unless PUBLIC is asked for explicitly.")
    public ResponseEntity<PlaylistResponse> createPlaylist(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody CreatePlaylistRequest request) {

        PlaylistResponse created = contentService.createPlaylist(caller.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/playlists")
    @PreAuthorize("hasAuthority('" + Permissions.PLAYLIST_WRITE_OWN + "')")
    @Operation(summary = "The caller's playlists")
    public ResponseEntity<List<PlaylistResponse>> myPlaylists(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(contentService.myPlaylists(caller.id()));
    }

    @GetMapping("/playlists/{playlistId}")
    @PreAuthorize("hasAuthority('" + Permissions.CONTENT_READ_PUBLISHED + "')")
    @Operation(summary = "One playlist with its items, in order")
    public ResponseEntity<PlaylistResponse> openPlaylist(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID playlistId) {

        return ResponseEntity.ok(contentService.openPlaylist(caller.id(), playlistId));
    }

    @PostMapping("/playlists/{playlistId}/items/{contentItemId}")
    @PreAuthorize("hasAuthority('" + Permissions.PLAYLIST_WRITE_OWN + "')")
    @Operation(summary = "Add an item to the end of a playlist")
    public ResponseEntity<Void> addToPlaylist(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID playlistId,
            @PathVariable UUID contentItemId) {

        contentService.addToPlaylist(caller.id(), playlistId, contentItemId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/playlists/{playlistId}/items/{contentItemId}")
    @PreAuthorize("hasAuthority('" + Permissions.PLAYLIST_WRITE_OWN + "')")
    @Operation(summary = "Remove an item from a playlist")
    public ResponseEntity<Void> removeFromPlaylist(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID playlistId,
            @PathVariable UUID contentItemId) {

        contentService.removeFromPlaylist(caller.id(), playlistId, contentItemId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/playlists/{playlistId}")
    @PreAuthorize("hasAuthority('" + Permissions.PLAYLIST_WRITE_OWN + "')")
    @Operation(summary = "Delete a playlist")
    public ResponseEntity<Void> deletePlaylist(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID playlistId) {

        contentService.deletePlaylist(caller.id(), playlistId);
        return ResponseEntity.noContent().build();
    }
}
