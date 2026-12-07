package com.company.ops.asset.terminal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "ssh_terminal_sessions")
public class SshTerminalSession {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "asset_id", nullable = false)
    private Long assetId;

    @Column(name = "asset_code", nullable = false, length = 64)
    private String assetCode;

    @Column(nullable = false, length = 253)
    private String hostname;

    @Column(nullable = false, length = 50)
    private String actor;

    @Column(name = "source_ip", nullable = false, length = 45)
    private String sourceIp;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TerminalSessionStatus status;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "connected_at")
    private Instant connectedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "end_reason", length = 80)
    private String endReason;

    @Column(name = "bytes_in", nullable = false)
    private long bytesIn;

    @Column(name = "bytes_out", nullable = false)
    private long bytesOut;

    @Column(name = "recording_object_key", length = 500)
    private String recordingObjectKey;

    @Column(name = "recording_checksum", length = 64)
    private String recordingChecksum;

    @Column(name = "recording_size_bytes")
    private Long recordingSizeBytes;

    protected SshTerminalSession() { }

    public SshTerminalSession(String id, Long assetId, String assetCode, String hostname,
                              String actor, String sourceIp, Instant startedAt) {
        this.id = id;
        this.assetId = assetId;
        this.assetCode = assetCode;
        this.hostname = hostname;
        this.actor = actor;
        this.sourceIp = sourceIp;
        this.status = TerminalSessionStatus.CONNECTING;
        this.startedAt = startedAt;
    }

    public void markOnline(Instant at) {
        if (status == TerminalSessionStatus.CONNECTING) {
            status = TerminalSessionStatus.ONLINE;
            connectedAt = at;
        }
    }

    public void finish(String reason, long inputBytes, long outputBytes, Instant at) {
        boolean wasConnected = connectedAt != null || status == TerminalSessionStatus.ONLINE;
        status = wasConnected ? TerminalSessionStatus.CLOSED : TerminalSessionStatus.FAILED;
        endedAt = at;
        endReason = reason;
        bytesIn = Math.max(0, inputBytes);
        bytesOut = Math.max(0, outputBytes);
    }

    public void attachRecording(String objectKey, String checksum, long sizeBytes) {
        recordingObjectKey = objectKey; recordingChecksum = checksum; recordingSizeBytes = sizeBytes;
    }

    public String getId() { return id; }
    public Long getAssetId() { return assetId; }
    public String getAssetCode() { return assetCode; }
    public String getHostname() { return hostname; }
    public String getActor() { return actor; }
    public String getSourceIp() { return sourceIp; }
    public TerminalSessionStatus getStatus() { return status; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getConnectedAt() { return connectedAt; }
    public Instant getEndedAt() { return endedAt; }
    public String getEndReason() { return endReason; }
    public long getBytesIn() { return bytesIn; }
    public long getBytesOut() { return bytesOut; }
    public String getRecordingObjectKey() { return recordingObjectKey; }
    public String getRecordingChecksum() { return recordingChecksum; }
    public Long getRecordingSizeBytes() { return recordingSizeBytes; }
}
