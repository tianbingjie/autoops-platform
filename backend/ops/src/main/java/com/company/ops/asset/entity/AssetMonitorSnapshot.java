package com.company.ops.asset.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

@Entity
@Table(name = "asset_monitor_snapshots",
        uniqueConstraints = @UniqueConstraint(name = "uk_monitor_snapshot_asset", columnNames = "asset_id"))
public class AssetMonitorSnapshot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Enumerated(EnumType.STRING)
    @Column(name = "availability_status", nullable = false, length = 20)
    private AssetAvailability availabilityStatus;

    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(name = "latency_ms")
    private Long latencyMs;

    @Column(name = "load_one")
    private Double loadOne;

    @Column(name = "memory_used_percent")
    private Double memoryUsedPercent;

    @Column(name = "disk_used_percent")
    private Double diskUsedPercent;

    @Column(name = "uptime_seconds")
    private Long uptimeSeconds;

    @Column(name = "status_message", length = 500)
    private String statusMessage;

    protected AssetMonitorSnapshot() {
    }

    public AssetMonitorSnapshot(Asset asset) {
        this.asset = asset;
        this.availabilityStatus = AssetAvailability.UNKNOWN;
        this.checkedAt = Instant.now();
        this.statusMessage = "尚未执行检查";
    }

    public void apply(AssetAvailability availabilityStatus, Instant checkedAt, Long latencyMs,
                      Double loadOne, Double memoryUsedPercent, Double diskUsedPercent,
                      Long uptimeSeconds, String statusMessage) {
        this.availabilityStatus = availabilityStatus;
        this.checkedAt = checkedAt;
        if (availabilityStatus == AssetAvailability.HEALTHY || availabilityStatus == AssetAvailability.WARNING) {
            this.lastSeenAt = checkedAt;
        }
        this.latencyMs = latencyMs;
        this.loadOne = loadOne;
        this.memoryUsedPercent = memoryUsedPercent;
        this.diskUsedPercent = diskUsedPercent;
        this.uptimeSeconds = uptimeSeconds;
        this.statusMessage = statusMessage;
    }

    public Long getId() { return id; }
    public Long getAssetId() { return asset.getId(); }
    public AssetAvailability getAvailabilityStatus() { return availabilityStatus; }
    public Instant getCheckedAt() { return checkedAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public Long getLatencyMs() { return latencyMs; }
    public Double getLoadOne() { return loadOne; }
    public Double getMemoryUsedPercent() { return memoryUsedPercent; }
    public Double getDiskUsedPercent() { return diskUsedPercent; }
    public Long getUptimeSeconds() { return uptimeSeconds; }
    public String getStatusMessage() { return statusMessage; }
}
