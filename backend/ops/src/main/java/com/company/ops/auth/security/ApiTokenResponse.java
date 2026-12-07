package com.company.ops.auth.security;

import java.time.Instant;
import java.util.Set;

public record ApiTokenResponse(Long id, String name, String tokenPrefix, Set<String> permissions,
                               Instant expiresAt, Instant lastUsedAt, Instant revokedAt,
                               Instant createdAt, boolean active) {
    static ApiTokenResponse from(ApiToken token) {
        return new ApiTokenResponse(token.getId(), token.getName(), token.getTokenPrefix(),
                token.permissionSet(), token.getExpiresAt(), token.getLastUsedAt(), token.getRevokedAt(),
                token.getCreatedAt(), token.isActive(Instant.now()));
    }
}
