package com.mindspace.media;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Shared HMAC-SHA256 signed-URL generation and verification for storage
 * providers served back through {@link MediaController}.
 */
public abstract class AbstractSignedUrlStorageProvider implements MediaStorageProvider {

    private final String signingSecret;
    private final String publicBaseUrl;

    protected AbstractSignedUrlStorageProvider(String signingSecret, String publicBaseUrl) {
        this.signingSecret = signingSecret;
        this.publicBaseUrl = publicBaseUrl.endsWith("/")
                ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1)
                : publicBaseUrl;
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

    /**
     * Checks a signed URL before the file is served.
     *
     * @return true if the signature matches and the link has not expired
     */
    public boolean isSignatureValid(String storageKey, long expiresAtEpochSecond, String signature) {
        if (Instant.now().getEpochSecond() > expiresAtEpochSecond) {
            return false;
        }
        return MessageDigest.isEqual(
                signatureFor(storageKey, expiresAtEpochSecond).getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }

    /** Reads the stored bytes back out for serving. */
    public abstract byte[] read(String storageKey);

    protected String publicBaseUrl() {
        return publicBaseUrl;
    }

    private String signatureFor(String storageKey, long expiresAtEpochSecond) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(
                    (storageKey + "|" + expiresAtEpochSecond).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", ex);
        }
    }
}
