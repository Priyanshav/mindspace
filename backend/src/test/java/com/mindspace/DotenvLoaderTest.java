package com.mindspace;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DotenvLoaderTest {

    @AfterEach
    void clearProps() {
        System.clearProperty("DATABASE_URL");
        System.clearProperty("DATABASE_USER");
        System.clearProperty("DATABASE_PASSWORD");
        System.clearProperty("spring.datasource.url");
        System.clearProperty("spring.datasource.username");
        System.clearProperty("spring.datasource.password");
        System.clearProperty("FRONTEND_BASE_URL");
        System.clearProperty("STORAGE_PUBLIC_BASE_URL");
        System.clearProperty("ALLOWED_ORIGINS");
        System.clearProperty("mindspace.frontend-base-url");
        System.clearProperty("mindspace.storage.public-base-url");
        System.clearProperty("mindspace.security.allowed-origins");
    }

    @Test
    void addsHttpsSchemeToRenderHostnames() {
        System.setProperty("FRONTEND_BASE_URL", "mindspace-web.onrender.com");
        System.setProperty("STORAGE_PUBLIC_BASE_URL", "mindspace-web.onrender.com");
        System.setProperty("ALLOWED_ORIGINS", "mindspace-web.onrender.com, https://custom.example.com");

        DotenvLoader.normalizeServiceUrls();

        assertThat(System.getProperty("mindspace.frontend-base-url"))
                .isEqualTo("https://mindspace-web.onrender.com");
        assertThat(System.getProperty("mindspace.storage.public-base-url"))
                .isEqualTo("https://mindspace-web.onrender.com");
        assertThat(System.getProperty("mindspace.security.allowed-origins"))
                .isEqualTo("https://mindspace-web.onrender.com,https://custom.example.com");
    }

    @Test
    void convertsPostgresqlUriToJdbcUrl() {
        System.setProperty("DATABASE_URL", "postgresql://dpg-123.frankfurt-postgres.render.com:5432/mindspace");

        DotenvLoader.normalizeDatabaseUrl();

        assertThat(System.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://dpg-123.frankfurt-postgres.render.com:5432/mindspace");
    }

    @Test
    void convertsPostgresUriAndExtractsEmbeddedCredentialsWhenUnset() {
        System.setProperty("DATABASE_URL", "postgres://mindspace_user:s3cret@db.example.com/mindspace?sslmode=require");

        DotenvLoader.normalizeDatabaseUrl();

        assertThat(System.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://db.example.com/mindspace?sslmode=require");
        assertThat(System.getProperty("spring.datasource.username")).isEqualTo("mindspace_user");
        assertThat(System.getProperty("spring.datasource.password")).isEqualTo("s3cret");
    }
}
