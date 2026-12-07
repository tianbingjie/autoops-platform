package com.company.ops.asset.dto;

import java.time.Instant;

public record SshConsoleCommandResponse(
        String command,
        String output,
        String errorOutput,
        int exitCode,
        long durationMs,
        Instant executedAt,
        boolean truncated
) {
    @Override
    public String toString() {
        return "SshConsoleCommandResponse[command=" + command + ", output=***, errorOutput=***, exitCode="
                + exitCode + ", durationMs=" + durationMs + ", executedAt=" + executedAt
                + ", truncated=" + truncated + "]";
    }
}
