package com.company.ops.asset.dto;

import com.company.ops.asset.entity.AssetAvailability;
import com.company.ops.asset.entity.AssetMonitorRecord;
import com.company.ops.asset.entity.AssetMonitorSnapshot;
import java.time.Instant;

public record AssetMonitorResponse(
        AssetAvailability availabilityStatus,
        Instant checkedAt,
        Instant lastSeenAt,
        Long latencyMs,
        Double loadOne,
        Double memoryUsedPercent,
        Double diskUsedPercent,
        Long uptimeSeconds,
        String statusMessage
) {
    public static AssetMonitorResponse unknown() {
        return new AssetMonitorResponse(AssetAvailability.UNKNOWN, null, null, null,
                null, null, null, null, "尚未执行检查");
    }

    public static AssetMonitorResponse from(AssetMonitorSnapshot snapshot) {
        if (snapshot == null) {
            return unknown();
        }
        return new AssetMonitorResponse(snapshot.getAvailabilityStatus(), snapshot.getCheckedAt(),
                snapshot.getLastSeenAt(), snapshot.getLatencyMs(), snapshot.getLoadOne(),
                snapshot.getMemoryUsedPercent(), snapshot.getDiskUsedPercent(),
                snapshot.getUptimeSeconds(), snapshot.getStatusMessage());
    }

    public static AssetMonitorResponse from(AssetMonitorRecord record) {
        return new AssetMonitorResponse(record.getAvailabilityStatus(), record.getCheckedAt(), null,
                record.getLatencyMs(), record.getLoadOne(), record.getMemoryUsedPercent(),
                record.getDiskUsedPercent(), record.getUptimeSeconds(), record.getStatusMessage());
    }
}
