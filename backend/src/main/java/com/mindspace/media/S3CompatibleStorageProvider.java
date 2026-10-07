package com.mindspace.media;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.net.URI;
import java.time.Duration;

/**
 * Stores uploads in Cloudflare R2, MinIO, or any other S3-compatible bucket.
 *
 * <p>One class covers all of them because they all speak the S3 API. In
 * production this points at R2; locally, if you want to exercise the real path,
 * it points at a MinIO container. Nothing here is specific to a vendor beyond
 * the endpoint URL.
 *
 * <h2>Why R2 rather than S3 for this product</h2>
 *
 * <p>Egress. Guided meditation videos are watched repeatedly, and on S3 every
 * view is billed bandwidth. R2 charges nothing for egress, which for a media
 * heavy product is the difference between a hosting bill that scales with
 * usage and one that does not. The trade is a smaller feature set, none of
 * which this application uses.
 *
 * <h2>Two clients, on purpose</h2>
 *
 * <p>{@link S3Client} uploads and deletes. {@link S3Presigner} produces signed
 * URLs. They are separate objects in the SDK because presigning is a local
 * cryptographic operation that makes no network call - which is why a signed
 * URL can be minted on every page load without a round trip to the bucket.
 */
public class S3CompatibleStorageProvider implements MediaStorageProvider {

    private static final Logger log = LoggerFactory.getLogger(S3CompatibleStorageProvider.class);

    private final S3Client s3Client;
    private final S3Presigner presigner;
    private final String bucket;
    private final String endpointForDisplay;

    /**
     * @param endpoint  the bucket endpoint, e.g.
     *                  "https://&lt;account&gt;.r2.cloudflarestorage.com"
     * @param region    "auto" for R2; a real region for AWS
     * @param accessKey the access key id
     * @param secretKey the secret access key
     * @param bucket    the bucket name
     */
    public S3CompatibleStorageProvider(String endpoint, String region,
                                       String accessKey, String secretKey, String bucket) {
        this.bucket = bucket;
        this.endpointForDisplay = endpoint;

        StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(accessKey, secretKey));

        this.s3Client = S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(credentials)
                // Path-style addressing, i.e. endpoint/bucket/key rather than
                // bucket.endpoint/key. R2 and MinIO both want this, and AWS
                // accepts it. Getting it wrong produces DNS errors that look
                // like network problems.
                .forcePathStyle(true)
                .build();

        this.presigner = S3Presigner.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(credentials)
                .build();

        log.info("Media uploads are going to the S3-compatible bucket {} at {}", bucket, endpoint);
    }

    @Override
    public void store(String storageKey, byte[] bytes, String mimeType) {

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(storageKey)
                .contentType(mimeType)
                // Tells the browser to download rather than render, for every
                // upload. Without it, an uploaded SVG or HTML file served from
                // our own domain executes in the user's session, which is
                // stored XSS. The content library sets its own disposition for
                // video and audio, which are safe to render inline.
                .contentDisposition("attachment")
                .build();

        s3Client.putObject(request, RequestBody.fromBytes(bytes));
    }

    @Override
    public String signedUrlFor(String storageKey, Duration validFor) {

        GetObjectPresignRequest request = GetObjectPresignRequest.builder()
                .signatureDuration(validFor)
                .getObjectRequest(GetObjectRequest.builder()
                        .bucket(bucket)
                        .key(storageKey)
                        .build())
                .build();

        return presigner.presignGetObject(request).url().toString();
    }

    @Override
    public void delete(String storageKey) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(storageKey)
                    .build());
        } catch (Exception ex) {
            // Same reasoning as the local provider: a failed bucket delete must
            // not stop the row being marked deleted, or the user's delete
            // button breaks permanently. The orphaned object is cleaned up by
            // the bucket lifecycle rule documented in DEPLOYMENT.md.
            log.error("Could not delete {} from bucket {}", storageKey, bucket, ex);
        }
    }

    @Override
    public String providerName() {
        return "S3-compatible bucket " + bucket + " at " + endpointForDisplay;
    }
}
