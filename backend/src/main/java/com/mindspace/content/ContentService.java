package com.mindspace.content;

import com.mindspace.billing.PlanGate;
import com.mindspace.common.audit.AuditActions;
import com.mindspace.common.audit.AuditLogWriter;
import com.mindspace.common.error.ConflictException;
import com.mindspace.common.error.ForbiddenException;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.content.dto.ContentItemResponse;
import com.mindspace.content.dto.ContentLibraryPage;
import com.mindspace.content.dto.CreateContentRequest;
import com.mindspace.content.dto.CreatePlaylistRequest;
import com.mindspace.content.dto.PlaylistResponse;
import com.mindspace.content.dto.ReviewContentRequest;
import com.mindspace.media.MediaAsset;
import com.mindspace.media.MediaAssetRepository;
import com.mindspace.media.MediaService;
import com.mindspace.notifications.NotificationService;
import com.mindspace.notifications.NotificationTypes;
import com.mindspace.social.ModerationStatus;
import com.mindspace.users.User;
import com.mindspace.users.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The video and music library.
 *
 * <h2>The three rules that shape this class</h2>
 *
 * <p><b>1. A user upload is never live until a human has approved it.</b> The
 * opposite of the social feed, and deliberately so - see {@link ContentItem}.
 * The library is where somebody goes at 2am looking for something calming, and
 * an unreviewed upload sitting in it is a much worse risk than a slow queue.
 *
 * <p><b>2. Only an administrator can publish official content.</b> "Official"
 * is a claim that the platform stands behind something, and it is checked
 * against {@link com.mindspace.security.Permissions#CONTENT_PUBLISH_OFFICIAL}
 * rather than being a field a client can set.
 *
 * <p><b>3. Playing something is not the same as being allowed to play it.</b>
 * Media URLs are minted here, after the published check, and expire. A client
 * never receives a URL for an item it may not play.
 */
@Service
public class ContentService {

    private static final Logger log = LoggerFactory.getLogger(ContentService.class);

    private static final int PAGE_SIZE = 20;

    /**
     * How many items one playlist may hold.
     *
     * <p>Two hundred. A limit exists so a single playlist cannot be used to
     * store unbounded rows, and it is high enough that no real listener will
     * meet it.
     */
    private static final int MAX_PLAYLIST_ITEMS = 200;

    private final ContentItemRepository contentItemRepository;
    private final ContentTagRepository contentTagRepository;
    private final ContentFavoriteRepository contentFavoriteRepository;
    private final PlaylistRepository playlistRepository;
    private final PlaylistItemRepository playlistItemRepository;
    private final MediaAssetRepository mediaAssetRepository;
    private final MediaService mediaService;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final PlanGate planGate;
    private final AuditLogWriter auditLogWriter;

    public ContentService(ContentItemRepository contentItemRepository,
                          ContentTagRepository contentTagRepository,
                          ContentFavoriteRepository contentFavoriteRepository,
                          PlaylistRepository playlistRepository,
                          PlaylistItemRepository playlistItemRepository,
                          MediaAssetRepository mediaAssetRepository,
                          MediaService mediaService,
                          UserRepository userRepository,
                          NotificationService notificationService,
                          PlanGate planGate,
                          AuditLogWriter auditLogWriter) {
        this.contentItemRepository = contentItemRepository;
        this.contentTagRepository = contentTagRepository;
        this.contentFavoriteRepository = contentFavoriteRepository;
        this.playlistRepository = playlistRepository;
        this.playlistItemRepository = playlistItemRepository;
        this.mediaAssetRepository = mediaAssetRepository;
        this.mediaService = mediaService;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.planGate = planGate;
        this.auditLogWriter = auditLogWriter;
    }

    // -----------------------------------------------------------------------
    // Browsing
    // -----------------------------------------------------------------------

    /**
     * The public library.
     *
     * @param viewerUserId null for a guest, which means nothing is marked
     *                     favourited
     * @param kind         VIDEO, AUDIO, or null for both
     * @param tag          filter to one tag, or null
     */
    @Transactional(readOnly = true)
    public ContentLibraryPage browse(UUID viewerUserId, String kind, String tag, int page) {

        String normalisedKind = normaliseKind(kind);

        Page<ContentItem> found = contentItemRepository.findPublished(
                normalisedKind, PageRequest.of(Math.max(0, page), PAGE_SIZE));

        List<ContentItem> items = new ArrayList<>(found.getContent());

        // Tag filtering happens here rather than in the query.
        //
        // Being honest about the trade: this filters one page at a time, so a
        // tag that matches two items on page one returns two items and still
        // says there is a page two. The alternative is a join on the tag table
        // inside the paged query, which is the correct answer and needs the
        // page count to come from the joined query too.
        //
        // With a library of a few hundred items this is not worth the
        // complexity. It is written down here so that whoever hits the limit
        // knows exactly what to change rather than discovering it as a bug.
        if (tag != null && !tag.isBlank()) {
            Set<UUID> matching = tagMatchIds(items, tag);
            items.removeIf(item -> !matching.contains(item.getId()));
        }

        return new ContentLibraryPage(
                toResponses(items, viewerUserId),
                contentTagRepository.findDistinctTags(),
                Math.max(0, page),
                found.hasNext());
    }

    /**
     * One item, with a playable URL, and counts a view.
     *
     * <p>The view is counted here rather than by a separate "I played it"
     * endpoint, because a client-reported play count is a number anybody can
     * make up.
     */
    @Transactional
    public ContentItemResponse open(UUID viewerUserId, UUID contentItemId) {

        ContentItem item = loadItem(contentItemId);

        boolean ownItem = viewerUserId != null && item.getOwnerUserId().equals(viewerUserId);

        if (!item.isPublished() && !ownItem) {
            // Not "forbidden": an unpublished item should be indistinguishable
            // from one that does not exist, or the id becomes a way to learn
            // what is sitting in the review queue.
            throw new NotFoundException("We couldn't find that.");
        }

        if (item.isPublished()) {
            contentItemRepository.incrementViewCount(contentItemId);
            // Re-read rather than trusting the copy in memory. See
            // ContentItemRepository.currentViewCount for why.
            item.setViewCount(contentItemRepository.currentViewCount(contentItemId));
        }

        return toResponses(List.of(item), viewerUserId).get(0);
    }

    /** Everything the caller has uploaded, including items still in review. */
    @Transactional(readOnly = true)
    public List<ContentItemResponse> myUploads(UUID ownerUserId) {
        return toResponses(
                contentItemRepository.findByOwnerUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(ownerUserId),
                ownerUserId);
    }

    // -----------------------------------------------------------------------
    // Adding to the library
    // -----------------------------------------------------------------------

    /**
     * A user contributing something.
     *
     * <p>Goes in as PENDING and unpublished, whatever the request says. The
     * request has no field for moderation status at all, which is the reliable
     * way to stop a client setting it.
     */
    @Transactional
    public ContentItemResponse uploadAsUser(UUID ownerUserId, CreateContentRequest request) {

        planGate.requireContentUploadAllowance(ownerUserId,
                contentItemRepository.countByOwnerUserIdAndDeletedAtIsNull(ownerUserId));

        ContentItem item = buildItem(ownerUserId, request, "USER");
        item.setModerationStatus(ModerationStatus.PENDING);

        ContentItem saved = contentItemRepository.save(item);
        saveTags(saved.getId(), request.tags());

        log.info("User {} submitted library item {} for review", ownerUserId, saved.getId());

        return toResponses(List.of(saved), ownerUserId).get(0);
    }

    /**
     * An administrator publishing official content.
     *
     * <p>Live immediately. Somebody with
     * {@link com.mindspace.security.Permissions#CONTENT_PUBLISH_OFFICIAL} is
     * the reviewer, so asking them to then approve their own upload would be
     * ceremony rather than a control.
     */
    @Transactional
    public ContentItemResponse publishAsOfficial(UUID adminUserId, CreateContentRequest request) {

        ContentItem item = buildItem(adminUserId, request, "OFFICIAL");
        item.setModerationStatus(ModerationStatus.APPROVED);
        item.setPublishedAt(Instant.now());

        ContentItem saved = contentItemRepository.save(item);
        saveTags(saved.getId(), request.tags());

        auditLogWriter.record(adminUserId, AuditActions.CONTENT_PUBLISHED,
                "CONTENT_ITEM", saved.getId());

        return toResponses(List.of(saved), adminUserId).get(0);
    }

    /** Shared setup for both routes into the library. */
    private ContentItem buildItem(UUID ownerUserId, CreateContentRequest request, String source) {

        MediaAsset asset = mediaAssetRepository.findById(request.mediaAssetId())
                .orElseThrow(() -> new NotFoundException("We couldn't find that upload."));

        // Checked, because the asset id comes from the client. Without this,
        // somebody could attach another user's file - including a private one -
        // to their own library item and have the platform serve it.
        if (!asset.getOwnerUserId().equals(ownerUserId)) {
            throw new ForbiddenException("That file was uploaded by somebody else.");
        }

        if (!"VIDEO".equals(asset.getKind()) && !"AUDIO".equals(asset.getKind())) {
            throw new ConflictException("WRONG_MEDIA_KIND",
                    "The library takes video and audio. That file is a "
                            + asset.getKind().toLowerCase(Locale.ROOT) + ".");
        }

        ContentItem item = new ContentItem();
        item.setTitle(request.title().trim());
        item.setDescription(request.description());
        item.setKind(asset.getKind());
        item.setSource(source);
        item.setOwnerUserId(ownerUserId);
        item.setMediaAssetId(asset.getId());
        item.setDurationSeconds(asset.getDurationSeconds());
        return item;
    }

    /**
     * Stores the tags, lower-cased and de-duplicated.
     *
     * <p>Normalising on the way in rather than on the way out. "Sleep",
     * "sleep" and "SLEEP" have to be one tag, and doing that in the query
     * instead means every read pays for it and an index cannot help.
     */
    private void saveTags(UUID contentItemId, List<String> tags) {

        if (tags == null || tags.isEmpty()) {
            return;
        }

        LinkedHashSet<String> cleaned = new LinkedHashSet<>();
        for (String tag : tags) {
            if (tag == null || tag.isBlank()) {
                continue;
            }
            String normalised = tag.trim().toLowerCase(Locale.ROOT);
            if (normalised.length() <= 40) {
                cleaned.add(normalised);
            }
        }

        for (String tag : cleaned) {
            contentTagRepository.save(new ContentTag(contentItemId, tag));
        }
    }

    // -----------------------------------------------------------------------
    // Review
    // -----------------------------------------------------------------------

    /** Uploads waiting for a decision, oldest first. */
    @Transactional(readOnly = true)
    public List<ContentItemResponse> awaitingReview(UUID reviewerUserId) {
        return toResponses(contentItemRepository.findAwaitingReview(), reviewerUserId);
    }

    /** Approves or rejects an upload, and tells the uploader either way. */
    @Transactional
    public ContentItemResponse review(UUID reviewerUserId, UUID contentItemId,
                                      ReviewContentRequest request) {

        ContentItem item = loadItem(contentItemId);

        if (request.approve()) {
            item.setModerationStatus(ModerationStatus.APPROVED);
            item.setPublishedAt(Instant.now());
        } else {
            item.setModerationStatus(ModerationStatus.REJECTED);
            // publishedAt is deliberately left alone. Clearing it would erase
            // the fact that something was once live, which matters when a
            // previously published item is later taken down.
        }

        item.setUpdatedAt(Instant.now());
        contentItemRepository.save(item);

        auditLogWriter.record(reviewerUserId,
                request.approve() ? AuditActions.CONTENT_PUBLISHED : AuditActions.CONTENT_REJECTED,
                "CONTENT_ITEM", contentItemId,
                request.approve() ? "Library upload approved." : "Library upload rejected.",
                Map.of("reason", request.reason()), null);

        notificationService.notifyUser(
                item.getOwnerUserId(),
                NotificationTypes.CONTENT_PUBLISHED,
                request.approve()
                        ? "\"" + item.getTitle() + "\" is now in the library"
                        : "\"" + item.getTitle() + "\" wasn't published",
                request.approve()
                        ? "Thanks for sharing it."
                        : "It didn't fit our library guidelines. You can ask about this "
                                + "from the Support page.",
                request.approve() ? "/library" : "/support");

        return toResponses(List.of(item), reviewerUserId).get(0);
    }

    // -----------------------------------------------------------------------
    // Favourites
    // -----------------------------------------------------------------------

    /**
     * Saves or unsaves an item.
     *
     * @return true if it is now favourited
     */
    @Transactional
    public boolean toggleFavourite(UUID userId, UUID contentItemId) {

        ContentItem item = loadItem(contentItemId);
        if (!item.isPublished()) {
            throw new NotFoundException("We couldn't find that.");
        }

        ContentFavorite.ContentFavoriteId key =
                new ContentFavorite.ContentFavoriteId(userId, contentItemId);

        if (contentFavoriteRepository.existsById(key)) {
            contentFavoriteRepository.deleteById(key);
            return false;
        }

        contentFavoriteRepository.save(new ContentFavorite(userId, contentItemId));
        return true;
    }

    /** Everything the caller has saved, newest first. */
    @Transactional(readOnly = true)
    public List<ContentItemResponse> favourites(UUID userId) {

        List<UUID> ids = new ArrayList<>();
        for (ContentFavorite favourite : contentFavoriteRepository
                .findByIdUserIdOrderByCreatedAtDesc(userId)) {
            ids.add(favourite.getId().getContentItemId());
        }

        if (ids.isEmpty()) {
            return List.of();
        }

        // Items that have since been unpublished are dropped rather than shown
        // as broken. Somebody's saved list should not be a way to keep reaching
        // content that was taken down.
        List<ContentItem> items = new ArrayList<>();
        for (ContentItem item : contentItemRepository.findAllById(ids)) {
            if (item.isPublished()) {
                items.add(item);
            }
        }

        return toResponses(items, userId);
    }

    // -----------------------------------------------------------------------
    // Playlists
    // -----------------------------------------------------------------------

    @Transactional
    public PlaylistResponse createPlaylist(UUID ownerUserId, CreatePlaylistRequest request) {

        Playlist playlist = new Playlist();
        playlist.setOwnerUserId(ownerUserId);
        playlist.setName(request.name().trim());

        // Anything that is not exactly "PUBLIC" becomes PRIVATE. A typo, a null
        // or a hopeful "public" all land on the safe side.
        playlist.setVisibility("PUBLIC".equals(request.visibility()) ? "PUBLIC" : "PRIVATE");

        Playlist saved = playlistRepository.save(playlist);
        return new PlaylistResponse(saved.getId(), saved.getName(), saved.getVisibility(),
                0, null, saved.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<PlaylistResponse> myPlaylists(UUID ownerUserId) {

        List<PlaylistResponse> responses = new ArrayList<>();
        for (Playlist playlist : playlistRepository.findByOwnerUserIdOrderByCreatedAtDesc(ownerUserId)) {
            responses.add(new PlaylistResponse(
                    playlist.getId(),
                    playlist.getName(),
                    playlist.getVisibility(),
                    playlistItemRepository.countByIdPlaylistId(playlist.getId()),
                    null,
                    playlist.getCreatedAt()));
        }
        return responses;
    }

    /** One playlist with its items in order. */
    @Transactional(readOnly = true)
    public PlaylistResponse openPlaylist(UUID viewerUserId, UUID playlistId) {

        Playlist playlist = playlistRepository.findById(playlistId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that playlist."));

        boolean isOwner = viewerUserId != null && playlist.getOwnerUserId().equals(viewerUserId);

        if (!isOwner && !"PUBLIC".equals(playlist.getVisibility())) {
            throw new NotFoundException("We couldn't find that playlist.");
        }

        List<UUID> itemIds = new ArrayList<>();
        for (PlaylistItem entry : playlistItemRepository.findByIdPlaylistIdOrderByPositionAsc(playlistId)) {
            itemIds.add(entry.getId().getContentItemId());
        }

        List<ContentItem> items = new ArrayList<>();
        if (!itemIds.isEmpty()) {
            // findAllById does not preserve the order asked for, so the items
            // are re-sorted into the playlist's own order afterwards. A
            // playlist that plays in a different order every time would be a
            // baffling bug.
            Map<UUID, ContentItem> byId = new HashMap<>();
            for (ContentItem item : contentItemRepository.findAllById(itemIds)) {
                byId.put(item.getId(), item);
            }
            for (UUID id : itemIds) {
                ContentItem item = byId.get(id);
                if (item != null && item.isPublished()) {
                    items.add(item);
                }
            }
        }

        return new PlaylistResponse(
                playlist.getId(),
                playlist.getName(),
                playlist.getVisibility(),
                items.size(),
                toResponses(items, viewerUserId),
                playlist.getCreatedAt());
    }

    /** Adds an item to the end of a playlist the caller owns. */
    @Transactional
    public void addToPlaylist(UUID ownerUserId, UUID playlistId, UUID contentItemId) {

        Playlist playlist = requireOwnPlaylist(ownerUserId, playlistId);

        ContentItem item = loadItem(contentItemId);
        if (!item.isPublished()) {
            throw new NotFoundException("We couldn't find that.");
        }

        long existing = playlistItemRepository.countByIdPlaylistId(playlistId);
        if (existing >= MAX_PLAYLIST_ITEMS) {
            throw new ConflictException("PLAYLIST_FULL",
                    "A playlist can hold " + MAX_PLAYLIST_ITEMS + " items.");
        }

        // Saving over an existing row is harmless - the primary key is the
        // pair, so adding the same track twice updates its position rather
        // than creating a duplicate.
        playlistItemRepository.save(
                new PlaylistItem(playlistId, contentItemId, (short) existing));

        playlist.setUpdatedAt(Instant.now());
        playlistRepository.save(playlist);
    }

    @Transactional
    public void removeFromPlaylist(UUID ownerUserId, UUID playlistId, UUID contentItemId) {

        requireOwnPlaylist(ownerUserId, playlistId);

        playlistItemRepository.deleteById(
                new PlaylistItem.PlaylistItemId(playlistId, contentItemId));
    }

    @Transactional
    public void deletePlaylist(UUID ownerUserId, UUID playlistId) {

        requireOwnPlaylist(ownerUserId, playlistId);

        playlistItemRepository.deleteByIdPlaylistId(playlistId);
        playlistRepository.deleteById(playlistId);
    }

    private Playlist requireOwnPlaylist(UUID ownerUserId, UUID playlistId) {

        Playlist playlist = playlistRepository.findById(playlistId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that playlist."));

        if (!playlist.getOwnerUserId().equals(ownerUserId)) {
            throw new NotFoundException("We couldn't find that playlist.");
        }
        return playlist;
    }

    // -----------------------------------------------------------------------
    // Turning rows into responses, in batches
    // -----------------------------------------------------------------------

    /**
     * Builds responses using a fixed number of queries.
     *
     * <p>Same pattern as the social feed: collect the ids, fetch each kind of
     * related data once for the whole batch, then assemble. Looking things up
     * inside the loop would be one query per item per kind of data.
     *
     * @param viewerUserId null for a guest
     */
    private List<ContentItemResponse> toResponses(List<ContentItem> items, UUID viewerUserId) {

        if (items.isEmpty()) {
            return List.of();
        }

        List<UUID> itemIds = items.stream().map(ContentItem::getId).toList();

        Map<UUID, List<String>> tagsByItem = new HashMap<>();
        for (ContentTag tag : contentTagRepository.findForItems(itemIds)) {
            tagsByItem
                    .computeIfAbsent(tag.getId().getContentItemId(), key -> new ArrayList<>())
                    .add(tag.getId().getTag());
        }

        Map<UUID, String> uploaderNames = new HashMap<>();
        Set<UUID> ownerIds = new HashSet<>();
        for (ContentItem item : items) {
            ownerIds.add(item.getOwnerUserId());
        }
        for (User user : userRepository.findAllById(ownerIds)) {
            uploaderNames.put(user.getId(), user.getDisplayName());
        }

        Set<UUID> favourited = new HashSet<>();
        if (viewerUserId != null) {
            favourited.addAll(
                    contentFavoriteRepository.findFavouritedIdsAmong(viewerUserId, itemIds));
        }

        List<ContentItemResponse> responses = new ArrayList<>();
        for (ContentItem item : items) {
            responses.add(toResponse(item, tagsByItem, uploaderNames, favourited));
        }
        return responses;
    }

    private ContentItemResponse toResponse(ContentItem item,
                                           Map<UUID, List<String>> tagsByItem,
                                           Map<UUID, String> uploaderNames,
                                           Set<UUID> favourited) {

        // The media URL is fetched per item rather than in a batch, because
        // signing is a local operation with no network call. See
        // S3CompatibleStorageProvider.
        String mediaUrl = null;
        boolean ready = false;
        String statusMessage = null;

        try {
            var asset = mediaAssetRepository.findById(item.getMediaAssetId());
            if (asset.isPresent()) {
                var assetResponse = mediaService.toResponse(asset.get());
                mediaUrl = assetResponse.url();
                ready = assetResponse.ready();
                statusMessage = assetResponse.statusMessage();
            } else {
                statusMessage = "This file is no longer available.";
            }
        } catch (Exception ex) {
            // A storage provider having a bad moment must not turn the whole
            // library page into a 500. The item renders without a play button
            // and says so.
            log.error("Could not build a media URL for content item {}", item.getId(), ex);
            statusMessage = "We couldn't load this right now. Please try again shortly.";
        }

        return new ContentItemResponse(
                item.getId(),
                item.getTitle(),
                item.getDescription(),
                item.getKind(),
                item.getSource(),
                uploaderNames.getOrDefault(item.getOwnerUserId(), "MindSpace"),
                tagsByItem.getOrDefault(item.getId(), List.of()),
                item.getDurationSeconds(),
                mediaUrl,
                ready,
                statusMessage,
                favourited.contains(item.getId()),
                contentFavoriteRepository.countByIdContentItemId(item.getId()),
                item.getViewCount(),
                item.getModerationStatus().name(),
                item.getPublishedAt());
    }

    // -----------------------------------------------------------------------
    // Small helpers
    // -----------------------------------------------------------------------

    /** The ids from this batch that carry the given tag. */
    private Set<UUID> tagMatchIds(List<ContentItem> items, String tag) {

        String wanted = tag.trim().toLowerCase(Locale.ROOT);

        Set<UUID> matching = new HashSet<>();
        for (ContentTag contentTag : contentTagRepository
                .findForItems(items.stream().map(ContentItem::getId).toList())) {
            if (contentTag.getId().getTag().equals(wanted)) {
                matching.add(contentTag.getId().getContentItemId());
            }
        }
        return matching;
    }

    /** Accepts "video", "VIDEO" or null; refuses anything else. */
    private String normaliseKind(String kind) {

        if (kind == null || kind.isBlank()) {
            return null;
        }

        String normalised = kind.trim().toUpperCase(Locale.ROOT);

        if (!"VIDEO".equals(normalised) && !"AUDIO".equals(normalised)) {
            throw new ConflictException("INVALID_KIND", "The library holds video and audio.");
        }
        return normalised;
    }

    private ContentItem loadItem(UUID contentItemId) {
        return contentItemRepository.findById(contentItemId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that."));
    }
}
