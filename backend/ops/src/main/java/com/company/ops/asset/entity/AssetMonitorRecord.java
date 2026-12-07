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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "asset_monitor_records")
public class AssetMonitorRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Enumerated(EnumType.STRING)
    @Column(name = "availability_status", nullable = false, length = 20)
    private AssetAvailability availabilityStatus;

    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;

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

    protected AssetMonitorRecord() {
    }

    public AssetMonitorRecord(Asset asset, AssetAvailability availabilityStatus, Instant checkedAt,
                              Long latencyMs, Double loadOne, Double memoryUsedPercent,
                              Double diskUsedPercent, Long uptimeSeconds, String statusMessage) {
        this.asset = asset;
        this.availabilityStatus = availabilityStatus;
        this.checkedAt = checkedAt;
        this.latencyMs = latencyMs;
        this.loadOne = loadOne;
        this.memoryUsedPercent = memoryUsedPercent;
        this.diskUsedPercent = diskUsedPercent;
        this.uptimeSeconds = uptimeSeconds;
        this.statusMessage = statusMessage;
    }

    public Long getId() { return id; }
    public AssetAvailability getAvailabilityStatus() { return availabilityStatus; }
    public Instant getCheckedAt() { return checkedAt; }
    public Long getLatencyMs() { return latencyMs; }
    public Double getLoadOne() { return loadOne; }
    public Double getMemoryUsedPercent() { return memoryUsedPercent; }
    public Double getDiskUsedPercent() { return diskUsedPercent; }
    public Long getUptimeSeconds() { return uptimeSeconds; }
    public String getStatusMessage() { return statusMessage; }
}
