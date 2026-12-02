package com.mindspace.media;

import com.mindspace.media.dto.MediaAssetResponse;
import com.mindspace.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

/**
 * Uploading files, and serving them back in development.
 *
 * <p>Uploads need only {@code isAuthenticated()} rather than a named
 * permission, because uploading is not itself a feature - it is a step in
 * posting, or setting an avatar, or submitting a licence document, and each of
 * those has its own permission. Requiring a separate upload permission would
 * mean granting it to every role, which tells you nothing.
 *
 * <p>What stops abuse is the per-kind size limits in {@link MediaService} and
 * the plan limit on how many library items a user may publish - not a
 * permission on this endpoint.
 */
@RestController
@RequestMapping("/api/media")
@Tag(name = "Media uploads")
public class MediaController {

    private final MediaService mediaService;
    private final MediaStorageProvider storageProvider;

    public MediaController(MediaService mediaService, MediaStorageProvider storageProvider) {
        this.mediaService = mediaService;
        this.storageProvider = storageProvider;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Upload a file",
            description = "Returns the asset id to attach to a post, profile or library item. "
                    + "The file type is determined from the file's bytes, and the browser's "
                    + "declared Content-Type is ignored. Returns 409 UNSUPPORTED_FILE_TYPE or "
                    + "409 FILE_TOO_LARGE.")
    public ResponseEntity<MediaAssetResponse> upload(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @RequestPart("file") MultipartFile file,
            @RequestParam(defaultValue = "misc") String purpose) {

        MediaAssetResponse uploaded = mediaService.upload(caller.id(), file, purpose);
        return ResponseEntity.status(HttpStatus.CREATED).body(uploaded);
    }

    @GetMapping("/{assetId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "One of the caller's own files, with a fresh signed URL",
            description = "Signed URLs expire, so the player calls this again when it needs "
                    + "a new one.")
    public ResponseEntity<MediaAssetResponse> ownAsset(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID assetId) {

        return ResponseEntity.ok(mediaService.ownAsset(caller.id(), assetId));
    }

    @DeleteMapping("/{assetId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Delete one of the caller's own files")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID assetId) {

        mediaService.deleteOwnAsset(caller.id(), assetId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Serves a file from the local development store.
     *
     * <h2>Why this exists, and why it is safe to be public</h2>
     *
     * <p>In production, signed URLs point straight at the object store and this
     * endpoint is never called. Locally there is no object store, so
     * {@link LocalFilesystemStorageProvider} produces URLs pointing here.
     *
     * <p>It carries no {@code @PreAuthorize} because a signed URL is the
     * credential - exactly as it is with the real bucket. An {@code <img>} tag
     * cannot send an {@code Authorization} header, which is the whole reason
     * signed URLs exist. What makes it safe is that the signature covers both
     * the key and the expiry, so a link cannot be edited to point elsewhere or
     * to last longer, and it stops working after fifteen minutes.
     *
     * <p>If the live provider is not the local one, this returns 404 rather
     * than existing as a dead route.
     */
    @GetMapping("/local/{encodedKey}")
    @Operation(summary = "Serve a local development file (not used in production)")
    public ResponseEntity<byte[]> serveLocalFile(
            @PathVariable String encodedKey,
            @RequestParam long expires,
            @RequestParam String signature) {

        if (!(storageProvider instanceof AbstractSignedUrlStorageProvider signedProvider)) {
            return ResponseEntity.notFound().build();
        }

        String storageKey = new String(
                Base64.getUrlDecoder().decode(encodedKey), StandardCharsets.UTF_8);

        if (!signedProvider.isSignatureValid(storageKey, expires, signature)) {
            // 403 rather than 404: the caller had a link, it just is not valid
            // any more, and "this link has expired" is the useful message.
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        byte[] bytes = signedProvider.read(storageKey);

        return ResponseEntity.ok()
                // Content-Disposition attachment for the same reason the real
                // provider sets it: an uploaded SVG or HTML file must never
                // render in the user's session.
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment")
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_OCTET_STREAM_VALUE)
                .body(bytes);
    }
}
