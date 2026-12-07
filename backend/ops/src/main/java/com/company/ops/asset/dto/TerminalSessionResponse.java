package com.company.ops.asset.dto;

import com.company.ops.asset.terminal.SshTerminalSession;
import com.company.ops.asset.terminal.TerminalSessionStatus;
import java.time.Instant;

public record TerminalSessionResponse(
        String id,
        Long assetId,
        String assetCode,
        String hostname,
        String actor,
        String sourceIp,
        TerminalSessionStatus status,
        Instant startedAt,
        Instant connectedAt,
        Instant endedAt,
        String endReason,
        long bytesIn,
        long bytesOut,
        boolean recordingAvailable,
        String recordingChecksum,
        Long recordingSizeBytes) {
    public static TerminalSessionResponse from(SshTerminalSession session) {
        return new TerminalSessionResponse(session.getId(), session.getAssetId(), session.getAssetCode(),
                session.getHostname(), session.getActor(), session.getSourceIp(), session.getStatus(),
                session.getStartedAt(), session.getConnectedAt(), session.getEndedAt(), session.getEndReason(),
                session.getBytesIn(), session.getBytesOut(), session.getRecordingObjectKey() != null,
                session.getRecordingChecksum(), session.getRecordingSizeBytes());
    }
}
