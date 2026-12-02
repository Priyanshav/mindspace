package com.mindspace;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Loads key-value pairs from a local {@code .env} file into JVM system
 * properties before Spring Boot initializes.
 *
 * <p>Real OS environment variables and explicit {@code -D} JVM properties
 * always win, so production, staging, CI, and Docker Compose environments are
 * unaffected. Looking in both {@code .env} and {@code ../.env} lets developers
 * run {@code mvn spring-boot:run} from {@code backend/} or {@code java -jar}
 * from the repository root without manually exporting variables first.
 */
final class DotenvLoader {

    private DotenvLoader() {
    }

    static void loadIfPresent() {
        Path envFile = findEnvFile();
        if (envFile == null) {
            return;
        }

        List<String> lines;
        try {
            lines = Files.readAllLines(envFile, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            return;
        }

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("export ")) {
                line = line.substring("export ".length()).trim();
            }

            int equalsIndex = line.indexOf('=');
            if (equalsIndex <= 0) {
                continue;
            }

            String key = line.substring(0, equalsIndex).trim();
            String value = stripSurroundingQuotes(line.substring(equalsIndex + 1).trim());

            if (key.isEmpty()) {
                continue;
            }
            // Respect explicit environment variables and JVM -D overrides.
            if (System.getenv(key) == null && System.getProperty(key) == null) {
                System.setProperty(key, value);
            }
            if ("SPRING_PROFILES_ACTIVE".equals(key)
                    && System.getenv("SPRING_PROFILES_ACTIVE") == null
                    && System.getProperty("spring.profiles.active") == null) {
                System.setProperty("spring.profiles.active", value);
            }
        }
    }

    /**
     * Converts libpq-style {@code postgres://} or {@code postgresql://} connection
     * strings (such as Render's managed Postgres {@code connectionString}) into a
     * Spring JDBC URL so Hikari/PostgreSQL driver accepts them seamlessly.
     */
    static void normalizeDatabaseUrl() {
        if (System.getProperty("spring.datasource.url") != null) {
            return;
        }
        String rawUrl = System.getenv("DATABASE_URL");
        if (rawUrl == null || rawUrl.isBlank()) {
            rawUrl = System.getProperty("DATABASE_URL");
        }
        if (rawUrl == null) {
            return;
        }
        String trimmed = rawUrl.trim();
        if (!(trimmed.startsWith("postgres://") || trimmed.startsWith("postgresql://"))) {
            return;
        }
        try {
            URI uri = URI.create(trimmed);
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return;
            }
            int port = uri.getPort();
            String path = uri.getRawPath();
            String query = uri.getRawQuery();
            StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(host);
            if (port > 0) {
                jdbc.append(':').append(port);
            }
            jdbc.append((path == null || path.isEmpty()) ? "/mindspace" : path);
            if (query != null && !query.isEmpty()) {
                jdbc.append('?').append(query);
            }
            System.setProperty("spring.datasource.url", jdbc.toString());

            String userInfo = uri.getRawUserInfo();
            if (userInfo != null && !userInfo.isEmpty()) {
                int colon = userInfo.indexOf(':');
                String user = colon >= 0 ? userInfo.substring(0, colon) : userInfo;
                String pass = colon >= 0 ? userInfo.substring(colon + 1) : "";
                if (isUnset("DATABASE_USER", "spring.datasource.username") && !user.isEmpty()) {
                    System.setProperty("spring.datasource.username",
                            URLDecoder.decode(user, StandardCharsets.UTF_8));
                }
                if (isUnset("DATABASE_PASSWORD", "spring.datasource.password") && !pass.isEmpty()) {
                    System.setProperty("spring.datasource.password",
                            URLDecoder.decode(pass, StandardCharsets.UTF_8));
                }
            }
        } catch (IllegalArgumentException ignored) {
            // Leave raw URL untouched if unparseable so Spring reports the exact error.
        }
    }

    /**
     * Ensures origin/base URL environment variables supplied as bare hostnames
     * (such as Render's {@code fromService.property: host}) include an
     * {@code https://} scheme before Spring Security CORS or URL builders read them.
     */
    static void normalizeServiceUrls() {
        normalizeUrlProperty("FRONTEND_BASE_URL", "mindspace.frontend-base-url", false);
        normalizeUrlProperty("STORAGE_PUBLIC_BASE_URL", "mindspace.storage.public-base-url", false);
        normalizeUrlProperty("ALLOWED_ORIGINS", "mindspace.security.allowed-origins", true);
    }

    private static void normalizeUrlProperty(String envKey, String springProp, boolean commaSeparated) {
        if (System.getProperty(springProp) != null) {
            return;
        }
        String raw = System.getenv(envKey);
        if (raw == null || raw.isBlank()) {
            raw = System.getProperty(envKey);
        }
        if (raw == null || raw.isBlank()) {
            return;
        }
        if (!commaSeparated) {
            String normalized = withSchemeIfMissing(raw);
            if (!normalized.equals(raw.trim())) {
                System.setProperty(springProp, normalized);
            }
            return;
        }
        String[] parts = raw.split(",");
        StringBuilder joined = new StringBuilder();
        boolean changed = false;
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String normalized = withSchemeIfMissing(trimmed);
            if (!normalized.equals(trimmed)) {
                changed = true;
            }
            if (!joined.isEmpty()) {
                joined.append(',');
            }
            joined.append(normalized);
        }
        if (changed && !joined.isEmpty()) {
            System.setProperty(springProp, joined.toString());
        }
    }

    private static String withSchemeIfMissing(String value) {
        String trimmed = value.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        String scheme = (trimmed.startsWith("localhost") || trimmed.startsWith("127.0.0.1"))
                ? "http://"
                : "https://";
        return scheme + trimmed;
    }

    private static boolean isUnset(String envName, String propName) {
        String env = System.getenv(envName);
        String prop = System.getProperty(envName);
        String springProp = System.getProperty(propName);
        return (env == null || env.isBlank())
                && (prop == null || prop.isBlank())
                && (springProp == null || springProp.isBlank());
    }

    private static Path findEnvFile() {
        for (Path candidate : List.of(Path.of(".env"), Path.of("..", ".env"))) {
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static String stripSurroundingQuotes(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }
}
