package com.company.ops.audit.dto;

import com.company.ops.audit.entity.AuditLog;
import java.time.Instant;

public record AuditLogResponse(Long id, String actor, String action, String resourceType,
                               String resourceId, String sourceIp, String result,
                               String details, Instant createdAt) {
    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(log.getId(), log.getActor(), log.getAction(), log.getResourceType(),
                log.getResourceId(), log.getSourceIp(), log.getResult(), log.getDetails(), log.getCreatedAt());
    }
}
