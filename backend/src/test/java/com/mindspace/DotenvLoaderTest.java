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
