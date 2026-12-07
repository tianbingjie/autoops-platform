package com.company.ops.asset.dto;

import java.time.Instant;

public record SshTerminalTicketResponse(String ticket, String webSocketPath, Instant expiresAt,
                                        int idleTimeoutSeconds, int maxSessionSeconds) {
    @Override
    public String toString() {
        return "SshTerminalTicketResponse[ticket=<redacted>, webSocketPath=<redacted>, expiresAt="
                + expiresAt + ", idleTimeoutSeconds=" + idleTimeoutSeconds
                + ", maxSessionSeconds=" + maxSessionSeconds + "]";
    }
}
