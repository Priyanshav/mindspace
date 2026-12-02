package com.mindspace.media;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class SignedUrlStorageTest {

    @Test
    void databaseProviderSignsAndVerifiesUrlRoundTrip() {
        JdbcTemplate jdbc = Mockito.mock(JdbcTemplate.class);
        DatabaseStorageProvider provider = new DatabaseStorageProvider(
                jdbc, "super-secret-signing-key", "https://mindspace-web.onrender.com/");

        String key = "posts/2026/12/sample.jpg";
        byte[] bytes = "hello".getBytes(StandardCharsets.UTF_8);
        provider.store(key, bytes, "image/jpeg");

        String signed = provider.signedUrlFor(key, Duration.ofMinutes(15));
        assertThat(signed).startsWith("https://mindspace-web.onrender.com/api/media/local/");

        URI uri = URI.create(signed);
        String query = uri.getRawQuery();
        long expires = Long.parseLong(query.split("&")[0].split("=")[1]);
        String signature = query.split("&")[1].split("=")[1];

        assertThat(provider.isSignatureValid(key, expires, signature)).isTrue();
        assertThat(provider.isSignatureValid("posts/2026/12/other.jpg", expires, signature)).isFalse();
        assertThat(provider.isSignatureValid(key, expires + 60, signature)).isFalse();
    }
}
