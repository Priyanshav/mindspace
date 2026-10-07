package com.mindspace.health;

import com.mindspace.common.dto.StatusResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;


/**
 * The health check used by the load balancer and by uptime monitoring.
 *
 * <p>It deliberately checks the database, not just "is the JVM running". A
 * backend that has lost its database connection pool cannot serve requests, and
 * a health check that ignores that would keep routing traffic to a broken
 * instance.
 *
 * <p>It returns no version numbers or internal detail, because it is a public
 * endpoint.
 */
@RestController
public class HealthController {

    private final JdbcTemplate jdbcTemplate;

    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/health")
    public ResponseEntity<StatusResponse> health() {
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return ResponseEntity.ok(new StatusResponse("UP"));
        } catch (Exception ex) {
            // 503 rather than 500: this instance is temporarily unable to
            // serve, which is what a load balancer needs to hear.
            return ResponseEntity.status(503).body(new StatusResponse("DOWN"));
        }
    }
}
