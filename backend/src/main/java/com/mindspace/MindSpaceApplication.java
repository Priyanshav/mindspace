package com.mindspace;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Application entry point.
 *
 * <p>This one jar can run in two modes, selected by Spring profile:
 * <ul>
 *   <li>{@code web} (default) - serves the HTTP API</li>
 *   <li>{@code worker}        - drains the media transcode queue instead</li>
 * </ul>
 * Same code, same image, different profile. See pom.xml for why we did not
 * split the worker into its own Maven module.
 */
@SpringBootApplication
@EnableScheduling
public class MindSpaceApplication {
    public static void main(String[] args) {
        DotenvLoader.loadIfPresent();
        DotenvLoader.normalizeDatabaseUrl();
        DotenvLoader.normalizeServiceUrls();
        SpringApplication.run(MindSpaceApplication.class, args);
    }
}
