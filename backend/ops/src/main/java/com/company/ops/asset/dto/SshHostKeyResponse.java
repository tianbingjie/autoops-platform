package com.company.ops.asset.dto;

import java.time.Instant;

public record SshHostKeyResponse(
        String algorithm,
        String fingerprint,
        Instant scannedAt,
        String warning
) {
}
