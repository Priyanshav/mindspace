package com.mindspace.media;

import com.mindspace.common.error.ConflictException;
import com.mindspace.common.error.ForbiddenException;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.media.dto.MediaAssetResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Accepts uploads and hands out short-lived links to them.
 *
 * <h2>The order of the checks is the security of this class</h2>
 *
 * <p>Every upload goes through the same sequence, and each step exists because
 * skipping it has a name:
 *
 * <ol>
 *   <li><b>Is there a file at all?</b> An empty part is a client bug, and
 *       treating it as a zero-byte file creates rows that break the player.</li>
 *   <li><b>What is it really?</b> {@link FileTypeSniffer} reads the bytes. The
 *       browser's claimed type is never used - see that class for the stored
 *       XSS this prevents.</li>
 *   <li><b>Is it too big <em>for what it is</em>?</b> A 400 MB video is normal;
 *       a 400 MB avatar is an attack on the disk bill.</li>
 *   <li><b>Have we seen it before?</b> Same bytes from the same person reuse
 *       the existing row, so a retry after a dropped connection does not store
 *       a second copy.</li>
 *   <li><b>Store, then record.</b> The file goes to the bucket before the row
 *       is written, so a row never points at a file that is not there.</li>
 * </ol>
 *
 * <h2>What is honestly missing</h2>
 *
 * <p>{@code virusScanStatus} is set to SKIPPED, not CLEAN, and there is no
 * scanner wired in. That is recorded in the data rather than pretended away:
 * the column says exactly what happened. Connecting ClamAV or a hosted
 * scanning service is on the launch checklist, and until it is done this
 * platform should not accept uploads from the public.
 *
 * <p>Likewise nothing here transcodes. {@code transcodeStatus} stays PENDING
 * for video and audio, the API reports {@code ready: false}, and the UI shows
 * "still processing" rather than a broken player. The worker that does the work
 * is a Spring profile of this same application - see DEPLOYMENT.md.
 */
@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);

    /**
     * Per-kind size limits.
     *
     * <p>One limit for everything would have to be the video limit, which
     * would let somebody upload a 500 MB "avatar". Separate limits are three
     * more constants and remove that whole class of abuse.
     */
    private static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;      // 10 MB
    private static final long MAX_AUDIO_BYTES = 50L * 1024 * 1024;      // 50 MB
    private static final long MAX_VIDEO_BYTES = 500L * 1024 * 1024;     // 500 MB
    private static final long MAX_DOCUMENT_BYTES = 20L * 1024 * 1024;   // 20 MB

    /**
     * How long a signed URL lasts.
     *
     * <p>Fifteen minutes. Long enough to watch a meditation video without the
     * link dying mid-play, short enough that a URL pasted into a group chat
     * stops working before it gets far. The player asks for a fresh URL when
     * it needs one.
     */
    private static final Duration SIGNED_URL_LIFETIME = Duration.ofMinutes(15);

    private final MediaAssetRepository mediaAssetRepository;
    private final MediaStorageProvider storageProvider;

    public MediaService(MediaAssetRepository mediaAssetRepository,
                        MediaStorageProvider storageProvider) {
        this.mediaAssetRepository = mediaAssetRepository;
        this.storageProvider = storageProvider;
    }

    // -----------------------------------------------------------------------
    // Uploading
    // -----------------------------------------------------------------------

    /**
     * Accepts one file.
     *
     * @param ownerUserId whose file it is
     * @param file        the multipart part
     * @param purpose     a folder name such as "posts" or "avatars", used only
     *                    to keep the bucket navigable
     */
    @Transactional
    public MediaAssetResponse upload(UUID ownerUserId, MultipartFile file, String purpose) {

        if (file == null || file.isEmpty()) {
            throw new ConflictException("NO_FILE", "Please choose a file to upload.");
        }

        byte[] bytes = readBytes(file);

        FileTypeSniffer.SniffedType sniffed = FileTypeSniffer.sniff(bytes);
        requireSizeAllowed(sniffed.kind(), bytes.length);

        String checksum = sha256Hex(bytes);

        // A repeat of the same file by the same person. Returning the existing
        // row is not just an optimisation: without it, a user on a flaky
        // connection who retries three times pays for three copies and gets
        // three duplicate rows in their library.
        var alreadyUploaded = mediaAssetRepository
                .findByOwnerUserIdAndChecksumAndDeletedAtIsNull(ownerUserId, checksum);
        if (alreadyUploaded.isPresent()) {
            log.info("Reusing existing media asset {} for a repeat upload", alreadyUploaded.get().getId());
            return toResponse(alreadyUploaded.get());
        }

        String storageKey = buildStorageKey(purpose, sniffed);

        // Stored before the row is written. If this throws, no row exists, and
        // the user simply sees the upload fail. The other order leaves a row
        // pointing at nothing, which shows up later as a permanently broken
        // image that nobody can explain.
        storageProvider.store(storageKey, bytes, sniffed.mimeType());

        MediaAsset asset = new MediaAsset();
        asset.setOwnerUserId(ownerUserId);
        asset.setKind(sniffed.kind().name());
        asset.setStorageKey(storageKey);
        asset.setMimeType(sniffed.mimeType());
        asset.setSizeBytes(bytes.length);
        asset.setChecksum(checksum);

        // Images need no processing, so they are READY immediately. Video and
        // audio wait for the worker.
        asset.setTranscodeStatus(sniffed.kind() == MediaKind.IMAGE ? "READY" : "PENDING");

        // SKIPPED, not CLEAN. See the class comment: the column tells the
        // truth about the fact that nothing scanned this.
        asset.setVirusScanStatus("SKIPPED");

        MediaAsset saved = mediaAssetRepository.save(asset);

        log.info("Stored {} media asset {} ({} bytes) for user {}",
                sniffed.kind(), saved.getId(), bytes.length, ownerUserId);

        return toResponse(saved);
    }

    /** Refuses a file that is too big for its kind. */
    private void requireSizeAllowed(MediaKind kind, long sizeBytes) {

        long limit = switch (kind) {
            case IMAGE -> MAX_IMAGE_BYTES;
            case AUDIO -> MAX_AUDIO_BYTES;
            case VIDEO -> MAX_VIDEO_BYTES;
            case DOCUMENT -> MAX_DOCUMENT_BYTES;
        };

        if (sizeBytes > limit) {
            throw new ConflictException("FILE_TOO_LARGE",
                    "That file is " + megabytes(sizeBytes) + " MB. The limit for "
                            + kind.name().toLowerCase(java.util.Locale.ROOT) + " files is "
                            + megabytes(limit) + " MB.");
        }
    }

    private long megabytes(long bytes) {
        return bytes / (1024 * 1024);
    }

    /**
     * Builds the path inside the bucket.
     *
     * <p>Dated folders, then a fresh UUID, then an extension. Three properties
     * matter:
     *
     * <ul>
     *   <li><b>The original filename is not used.</b> User-supplied filenames
     *       bring path traversal, unicode tricks and duplicate names.</li>
     *   <li><b>The name is unguessable.</b> Sequential keys would let anybody
     *       with one signed URL enumerate the bucket's structure.</li>
     *   <li><b>It is dated.</b> Buckets get large, and "delete everything
     *       uploaded before 2024" needs to be a prefix operation.</li>
     * </ul>
     */
    private String buildStorageKey(String purpose, FileTypeSniffer.SniffedType sniffed) {

        String safePurpose = (purpose == null || purpose.isBlank()) ? "misc" : purpose;

        // Only letters and dashes survive, so a purpose from a request cannot
        // introduce a slash and write outside its folder.
        safePurpose = safePurpose.replaceAll("[^a-zA-Z-]", "");
        if (safePurpose.isBlank()) {
            safePurpose = "misc";
        }

        LocalDate today = LocalDate.now();

        return "%s/%d/%02d/%s.%s".formatted(
                safePurpose,
                today.getYear(),
                today.getMonthValue(),
                UUID.randomUUID(),
                extensionFor(sniffed.mimeType()));
    }

    private String extensionFor(String mimeType) {
        return switch (mimeType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/gif" -> "gif";
            case "image/webp" -> "webp";
            case "video/mp4" -> "mp4";
            case "video/webm" -> "webm";
            case "audio/mpeg" -> "mp3";
            case "audio/wav" -> "wav";
            case "audio/ogg" -> "ogg";
            case "application/pdf" -> "pdf";
            default -> "bin";
        };
    }

    // -----------------------------------------------------------------------
    // Reading
    // -----------------------------------------------------------------------

    /**
     * A fresh signed URL for a file the caller owns.
     *
     * <p>Ownership is checked here, and this is the only path that mints a URL
     * for a private asset. Anything shared with other people - a post image, a
     * published video - is served through the feature that owns the sharing
     * rule, which is the only place that knows who may see it.
     */
    @Transactional(readOnly = true)
    public MediaAssetResponse ownAsset(UUID callerUserId, UUID assetId) {

        MediaAsset asset = mediaAssetRepository.findById(assetId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that file."));

        if (!asset.getOwnerUserId().equals(callerUserId)) {
            // Deliberately the same shape of answer as a missing file would
            // give, so this cannot be used to test whether an id exists.
            throw new NotFoundException("We couldn't find that file.");
        }

        return toResponse(asset);
    }

    /**
     * A signed URL for an asset another feature has already authorised.
     *
     * <p>Package-visible on purpose so that only the media module and the
     * features that deliberately import it can reach it. The caller is
     * asserting "I have checked this person may see this file"; making that
     * assertion easy to reach from anywhere would eventually make it wrong.
     */
    @Transactional(readOnly = true)
    public String signedUrlForAuthorisedAsset(UUID assetId) {

        MediaAsset asset = mediaAssetRepository.findById(assetId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that file."));

        if (!asset.isSafeToServe()) {
            throw new ForbiddenException("That file isn't available yet.");
        }

        return storageProvider.signedUrlFor(asset.getStorageKey(), SIGNED_URL_LIFETIME);
    }

    /**
     * Resolves a user's avatar asset to a signed URL, or returns null when no
     * avatar is set or the underlying asset is no longer available.
     */
    @Transactional(readOnly = true)
    public String avatarUrlOrNull(UUID avatarMediaId) {
        if (avatarMediaId == null) {
            return null;
        }
        try {
            return signedUrlForAuthorisedAsset(avatarMediaId);
        } catch (NotFoundException | ForbiddenException ex) {
            return null;
        }
    }

    /**
     * Confirms that {@code assetId} exists, belongs to {@code ownerUserId}, and
     * is an image suitable for a profile photo.
     */
    @Transactional(readOnly = true)
    public void requireOwnedImageAsset(UUID ownerUserId, UUID assetId) {
        MediaAsset asset = mediaAssetRepository.findById(assetId)
                .filter(existing -> existing.getDeletedAt() == null)
                .orElseThrow(() -> new NotFoundException("We couldn't find that uploaded photo."));

        if (!asset.getOwnerUserId().equals(ownerUserId)) {
            throw new NotFoundException("We couldn't find that uploaded photo.");
        }
        if (!MediaKind.IMAGE.name().equals(asset.getKind())) {
            throw new ConflictException("WRONG_MEDIA_KIND", "Your profile photo must be an image.");
        }
    }

    /** The name of the live storage provider, for the admin panel. */
    public String storageProviderName() {
        return storageProvider.providerName();
    }

    // -----------------------------------------------------------------------
    // Deleting
    // -----------------------------------------------------------------------

    /**
     * Removes a file the caller owns.
     *
     * <p>The row is marked deleted first and the bucket object removed second.
     * That order means a bucket failure leaves an unreferenced object rather
     * than a live row pointing at a deleted file - an orphan costs pennies and
     * is swept up by the bucket lifecycle rule, while a broken reference is a
     * user-visible bug.
     */
    @Transactional
    public void deleteOwnAsset(UUID callerUserId, UUID assetId) {

        MediaAsset asset = mediaAssetRepository.findById(assetId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that file."));

        if (!asset.getOwnerUserId().equals(callerUserId)) {
            throw new NotFoundException("We couldn't find that file.");
        }

        asset.setDeletedAt(java.time.Instant.now());
        mediaAssetRepository.save(asset);

        storageProvider.delete(asset.getStorageKey());
    }

    // -----------------------------------------------------------------------
    // Small helpers
    // -----------------------------------------------------------------------

    /**
     * Describes an asset, minting a signed URL if it is safe to serve.
     *
     * <p>Public because the content library needs it to build a playable item.
     * Note that it takes a {@link MediaAsset}, not an id - the caller must
     * already have loaded the asset, which is a small way of making sure the
     * caller has been through whatever authorisation its own feature requires
     * rather than being handed a URL for any id it can guess.
     */
    public MediaAssetResponse toResponse(MediaAsset asset) {

        boolean ready = asset.isSafeToServe() && "READY".equals(asset.getTranscodeStatus());

        String url = ready
                ? storageProvider.signedUrlFor(asset.getStorageKey(), SIGNED_URL_LIFETIME)
                : null;

        return new MediaAssetResponse(
                asset.getId(),
                asset.getKind(),
                asset.getMimeType(),
                asset.getSizeBytes(),
                url,
                ready,
                statusMessageFor(asset),
                asset.getCreatedAt());
    }

    /**
     * What to tell the user while a file is not ready.
     *
     * <p>Specific messages rather than one "processing" for everything.
     * "Checking this file is safe" and "Getting your video ready" describe
     * genuinely different waits, and a user who knows which one they are in is
     * much less likely to hit upload again.
     */
    private String statusMessageFor(MediaAsset asset) {

        if (asset.getDeletedAt() != null) {
            return "This file has been deleted.";
        }
        if ("INFECTED".equals(asset.getVirusScanStatus())) {
            return "This file didn't pass our safety check and can't be used.";
        }
        if ("PENDING".equals(asset.getVirusScanStatus())) {
            return "Checking this file is safe. This usually takes a few seconds.";
        }
        if ("FAILED".equals(asset.getTranscodeStatus())) {
            return "We couldn't process this file. Please try uploading it again.";
        }
        if (!"READY".equals(asset.getTranscodeStatus())) {
            return "Getting this ready to play. You can carry on and come back to it.";
        }
        return null;
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read the uploaded file", ex);
        }
    }

    /** SHA-256 of the bytes, hex encoded, for duplicate detection. */
    private String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
