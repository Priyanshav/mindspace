package com.mindspace.media;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Path;
import java.util.Arrays;

/**
 * Chooses the storage provider, and refuses a dangerous choice in production.
 *
 * <h2>The important part is the exception</h2>
 *
 * <p>Selecting a provider by configuration is ordinary. The part worth reading
 * is that this class <b>refuses to start</b> if the production profile is
 * active and no bucket is configured.
 *
 * <p>Without that check, a missing environment variable in production is not an
 * error - it silently falls back to the local filesystem, the application
 * starts, uploads appear to work, and people's photos are written to a
 * container's ephemeral disk. They vanish on the next deploy. Nothing alerts,
 * because nothing failed.
 *
 * <p>Failing at startup turns a silent, permanent data loss into a deployment
 * that does not go out. That is the trade to make every time.
 */
@Configuration
public class MediaStorageConfiguration {

    private static final Logger log = LoggerFactory.getLogger(MediaStorageConfiguration.class);

    @Bean
    public MediaStorageProvider mediaStorageProvider(
            Environment environment,
            JdbcTemplate jdbcTemplate,
            @Value("${mindspace.security.jwt-secret:}") String jwtSecret,
            @Value("${mindspace.storage.local-directory:./local-uploads}") String localDirectory,
            @Value("${mindspace.storage.local-signing-secret:dev-only-local-signing-secret}")
            String localSigningSecret,
            @Value("${mindspace.storage.public-base-url:http://localhost:8080}") String publicBaseUrl,
            @Value("${mindspace.storage.s3.endpoint:}") String endpoint,
            @Value("${mindspace.storage.s3.region:auto}") String region,
            @Value("${mindspace.storage.s3.access-key:}") String accessKey,
            @Value("${mindspace.storage.s3.secret-key:}") String secretKey,
            @Value("${mindspace.storage.s3.bucket:}") String bucket) {

        boolean bucketConfigured = !endpoint.isBlank()
                && !accessKey.isBlank()
                && !secretKey.isBlank()
                && !bucket.isBlank();

        boolean productionProfile = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        boolean stagingProfile = Arrays.asList(environment.getActiveProfiles()).contains("staging");

        if (bucketConfigured) {
            return new S3CompatibleStorageProvider(endpoint, region, accessKey, secretKey, bucket);
        }

        if (productionProfile) {
            throw new IllegalStateException("""
                    Refusing to start: the prod profile is active but no object storage \
                    bucket is configured.

                    Falling back to local disk here would look like it worked and would \
                    then lose every upload on the next deploy, with nothing to alert on. \
                    Set these and restart:

                      MINDSPACE_STORAGE_S3_ENDPOINT
                      MINDSPACE_STORAGE_S3_ACCESS_KEY
                      MINDSPACE_STORAGE_S3_SECRET_KEY
                      MINDSPACE_STORAGE_S3_BUCKET

                    See DEPLOYMENT.md for how to create an R2 bucket and its token.\
                    """);
        }

        if (stagingProfile) {
            String effectiveSecret =
                    "dev-only-local-signing-secret".equals(localSigningSecret) && !jwtSecret.isBlank()
                            ? jwtSecret
                            : localSigningSecret;
            return new DatabaseStorageProvider(jdbcTemplate, effectiveSecret, publicBaseUrl);
        }

        log.warn("No object storage configured. Uploads will go to the local filesystem, "
                + "which is fine for development and will not survive a deploy.");

        return new LocalFilesystemStorageProvider(
                Path.of(localDirectory), localSigningSecret, publicBaseUrl);
    }
}
