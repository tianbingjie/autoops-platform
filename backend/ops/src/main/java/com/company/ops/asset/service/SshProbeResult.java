package com.company.ops.asset.service;

import com.company.ops.asset.entity.AssetAvailability;
import java.time.Instant;

public record SshProbeResult(
        AssetAvailability availabilityStatus,
        Instant checkedAt,
        Long latencyMs,
        Double loadOne,
        Double memoryUsedPercent,
        Double diskUsedPercent,
        Long uptimeSeconds,
        String statusMessage
) {
    public static SshProbeResult unreachable(String message) {
        return new SshProbeResult(AssetAvailability.UNREACHABLE, Instant.now(), null,
                null, null, null, null, message);
    }
}
