package com.company.ops.system;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.beans.factory.annotation.Value;

@RestController
@RequestMapping("/api/system")
public class SystemHealthController {
    private final JdbcTemplate jdbcTemplate;
    private final String webhookUrl;
    private final String recordingDirectory;
    private final String highRiskCommandMode;

    public SystemHealthController(JdbcTemplate jdbcTemplate,
                                  @Value("${app.notification.webhook-url:}") String webhookUrl,
                                  @Value("${app.web-ssh.recording-directory:./data/session-recordings}") String recordingDirectory,
                                  @Value("${app.web-ssh.high-risk-command-mode:BLOCK}") String highRiskCommandMode) {
        this.jdbcTemplate = jdbcTemplate;
        this.webhookUrl = webhookUrl;
        this.recordingDirectory = recordingDirectory;
        this.highRiskCommandMode = highRiskCommandMode;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now());
        try {
            jdbcTemplate.queryForObject("select 1", Integer.class);
            body.put("status", "UP");
            body.put("database", "UP");
            return ResponseEntity.ok(body);
        } catch (RuntimeException exception) {
            body.put("status", "DOWN");
            body.put("database", "DOWN");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
        }
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("assets", count("select count(*) from cmdb_assets"));
        result.put("healthyAssets", count("select count(*) from asset_monitor_snapshots where availability_status='HEALTHY'"));
        result.put("unreachableAssets", count("select count(*) from asset_monitor_snapshots where availability_status='UNREACHABLE'"));
        result.put("firingAlerts", count("select count(*) from alert_events where status in ('FIRING','ACKNOWLEDGED')"));
        result.put("criticalAlerts", count("select count(*) from alert_events where status in ('FIRING','ACKNOWLEDGED') and severity='CRITICAL'"));
        result.put("onlineSessions", count("select count(*) from ssh_terminal_sessions where status in ('CONNECTING','ONLINE')"));
        result.put("runningJobs", count("select count(*) from automation_jobs where status='RUNNING'"));
        result.put("pendingApprovals", count("select count(*) from automation_jobs where status='PENDING_APPROVAL'")
                + count("select count(*) from temporary_access_requests where status='PENDING'")
                + count("select count(*) from work_orders where status='PENDING_APPROVAL'"));
        result.put("openIncidents", count("select count(*) from work_orders where type='INCIDENT' and status not in ('RESOLVED','CLOSED','REJECTED')"));
        result.put("enabledSchedules", count("select count(*) from job_schedules where enabled=true"));
        return result;
    }

    @GetMapping("/capabilities")
    public Map<String, Object> capabilities() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sessionRecording", Map.of("status", "ENABLED", "backend", "FILESYSTEM",
                "location", recordingDirectory, "tamperCheck", "SHA-256"));
        result.put("highRiskCommandPolicy", Map.of("status", "ENABLED", "mode", highRiskCommandMode));
        result.put("notificationWebhook", Map.of("status", webhookUrl.isBlank() ? "NOT_CONFIGURED" : "ENABLED"));
        result.put("identityProvider", Map.of("status", "LOCAL_JWT", "external", "NOT_CONFIGURED"));
        result.put("multiInstanceSessionCoordination", Map.of("status", "LOCAL_ONLY", "redis", "NOT_CONFIGURED"));
        result.put("objectStorage", Map.of("status", "LOCAL_FILESYSTEM", "s3", "NOT_CONFIGURED"));
        result.put("protocolGateways", Map.of("ssh", "ENABLED", "kubernetes", "NOT_CONFIGURED",
                "database", "NOT_CONFIGURED", "rdp", "NOT_CONFIGURED"));
        return result;
    }

    private long count(String sql) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }
}
