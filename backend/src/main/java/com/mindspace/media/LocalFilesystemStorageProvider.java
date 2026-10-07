package com.mindspace.media;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Stores uploads in a folder on disk. For local development only.
 *
 * <p>This is the default provider, so that somebody who has just cloned the
 * repository can upload an avatar without a Cloudflare account. It is refused
 * at startup in the production profile - see {@link MediaStorageConfiguration}.
 *
 * <h2>How the signed URL works, and what it is not</h2>
 *
 * <p>A real object store signs URLs with the bucket's credentials. There is no
 * bucket here, so this class produces a URL carrying an expiry and an HMAC of
 * the key and expiry, which {@link MediaController} checks before serving the
 * file. That gives local development the same shape of behaviour as production:
 * links expire, and a link cannot be edited to point at a different file.
 *
 * <p>What it is not is a security boundary you should rely on. The files sit
 * unencrypted in a folder, anybody with shell access can read them, and there
 * is no redundancy. That is fine for a laptop and unacceptable for real
 * people's uploads, which is why production refuses to start with this
 * provider selected.
 */
public class LocalFilesystemStorageProvider implements MediaStorageProvider {

    private static final Logger log = LoggerFactory.getLogger(LocalFilesystemStorageProvider.class);

    private final Path rootDirectory;
    private final String signingSecret;
    private final String publicBaseUrl;

    /**
     * @param rootDirectory where files go, e.g. "./local-uploads"
     * @param signingSecret used to sign local URLs; any long random string
     * @param publicBaseUrl the API's own base URL, e.g. "http://localhost:8080"
     */
    public LocalFilesystemStorageProvider(Path rootDirectory, String signingSecret,
                                          String publicBaseUrl) {
        this.rootDirectory = rootDirectory;
        this.signingSecret = signingSecret;
        this.publicBaseUrl = publicBaseUrl;

        try {
            Files.createDirectories(rootDirectory);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not create the local upload folder", ex);
        }

        log.warn("Media uploads are being stored on the local filesystem at {}. "
                + "This is for development only.", rootDirectory.toAbsolutePath());
    }

    @Override
    public void store(String storageKey, byte[] bytes, String mimeType) {
        try {
            Path destination = resolveSafely(storageKey);
            Files.createDirectories(destination.getParent());
            Files.write(destination, bytes);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not save " + storageKey, ex);
        }
    }

    @Override
    public String signedUrlFor(String storageKey, Duration validFor) {

        long expiresAtEpochSecond = Instant.now().plus(validFor).getEpochSecond();
        String signature = signatureFor(storageKey, expiresAtEpochSecond);

        return publicBaseUrl + "/api/media/local/"
                + Base64.getUrlEncoder().withoutPadding().encodeToString(storageKey.getBytes(StandardCharsets.UTF_8))
                + "?expires=" + expiresAtEpochSecond
                + "&signature=" + signature;
    }

    @Override
    public void delete(String storageKey) {
        try {
            Files.deleteIfExists(resolveSafely(storageKey));
        } catch (IOException ex) {
            // Logged, not thrown. A file that will not delete must not stop the
            // database row from being marked deleted, or the user's "delete
            // this" button fails forever.
            log.error("Could not delete local file {}", storageKey, ex);
        }
    }

    @Override
    public String providerName() {
        return "Local filesystem (development only) at " + rootDirectory.toAbsolutePath();
    }

    // -----------------------------------------------------------------------
    // Serving, used by MediaController
    // -----------------------------------------------------------------------

    /**
     * Checks a local signed URL before the file is served.
     *
     * @return true if the signature matches and the link has not expired
     */
    public boolean isSignatureValid(String storageKey, long expiresAtEpochSecond, String signature) {

        if (Instant.now().getEpochSecond() > expiresAtEpochSecond) {
            return false;
        }

        // Constant-time comparison. Overkill for a development provider, and
        // included so that nobody copies this method into the real one and
        // introduces a timing oracle on the way.
        return java.security.MessageDigest.isEqual(
                signatureFor(storageKey, expiresAtEpochSecond).getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }

    /** Reads the bytes back out. */
    public byte[] read(String storageKey) {
        try {
            return Files.readAllBytes(resolveSafely(storageKey));
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read " + storageKey, ex);
        }
    }

    // -----------------------------------------------------------------------
    // Internals
    // -----------------------------------------------------------------------

    /**
     * HMAC-SHA256 over the key and the expiry.
     *
     * <p>HMAC rather than a plain SHA-256 of secret-then-message. The plain
     * version is vulnerable to length extension, which would in principle let
     * somebody who has seen one signature forge another for a longer key. It is
     * an unlikely attack on a development-only provider, and HMAC is three
     * lines, so there is no reason to get it wrong.
     *
     * <p>Both the key and the expiry are inside the signature, so neither can
     * be changed independently - editing the expiry to next year invalidates
     * the link rather than extending it.
     */
    private String signatureFor(String storageKey, long expiresAtEpochSecond) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(
                    (storageKey + "|" + expiresAtEpochSecond).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            // HmacSHA256 is required by every Java platform, so this cannot
            // happen. Wrapped rather than declared so callers stay readable.
            throw new IllegalStateException("HMAC-SHA256 is unavailable", ex);
        }
    }

    /**
     * Turns a storage key into a path, refusing anything that escapes the root.
     *
     * <p>Without this check, a key of {@code ../../etc/passwd} would be a path
     * traversal, and the keys are partly derived from user input. Resolving and
     * then comparing against the root is the plain way to say "must be inside
     * this folder".
     */
    private Path resolveSafely(String storageKey) {

        Path resolved = rootDirectory.resolve(storageKey).normalize();

        if (!resolved.startsWith(rootDirectory.normalize())) {
            throw new IllegalArgumentException("Refusing a storage key that escapes the root: "
                    + storageKey);
        }
        return resolved;
    }
}
