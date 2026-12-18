package com.omnimemory.common.health;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes lightweight liveness and database readiness endpoints for the OmniMemory AI service.
 */
@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

    public record HealthResponse(String status, String service, Instant timestamp) {}

    public record ReadinessResponse(String status, String database, Instant timestamp) {}

    private final ObjectProvider<DataSource> dataSourceProvider;

    public HealthController(ObjectProvider<DataSource> dataSourceProvider) {
        this.dataSourceProvider = dataSourceProvider;
    }

    @GetMapping
    public HealthResponse health() {
        return new HealthResponse("UP", "omnimemory-ai", Instant.now());
    }

    @GetMapping("/ready")
    public ResponseEntity<ReadinessResponse> ready() {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource == null) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new ReadinessResponse("DOWN", "DOWN", Instant.now()));
        }
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement("SELECT 1");
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
                return ResponseEntity.ok(new ReadinessResponse("UP", "UP", Instant.now()));
            }
        } catch (Exception ignored) {
            // Do not leak internal database details on readiness failure.
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ReadinessResponse("DOWN", "DOWN", Instant.now()));
    }
}
