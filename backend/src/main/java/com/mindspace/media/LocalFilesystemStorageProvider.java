package com.mindspace.media;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Stores uploads in a folder on disk. For local development only.
 *
 * <p>This is the default provider, so that somebody who has just cloned the
 * repository can upload an avatar without a Cloudflare account. It is refused
 * at startup in the production profile - see {@link MediaStorageConfiguration}.
 */
public class LocalFilesystemStorageProvider extends AbstractSignedUrlStorageProvider {

    private static final Logger log = LoggerFactory.getLogger(LocalFilesystemStorageProvider.class);

    private final Path rootDirectory;

    /**
     * @param rootDirectory where files go, e.g. "./local-uploads"
     * @param signingSecret used to sign local URLs; any long random string
     * @param publicBaseUrl the API's own base URL, e.g. "http://localhost:8080"
     */
    public LocalFilesystemStorageProvider(Path rootDirectory, String signingSecret,
                                          String publicBaseUrl) {
        super(signingSecret, publicBaseUrl);
        this.rootDirectory = rootDirectory;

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

    /** Reads the bytes back out. */
    @Override
    public byte[] read(String storageKey) {
        try {
            return Files.readAllBytes(resolveSafely(storageKey));
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read " + storageKey, ex);
        }
    }

    /**
     * Turns a storage key into a path, refusing anything that escapes the root.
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
