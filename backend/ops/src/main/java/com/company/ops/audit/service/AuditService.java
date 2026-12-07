package com.company.ops.audit.service;

import com.company.ops.audit.entity.AuditLog;
import com.company.ops.audit.repository.AuditLogRepository;
import org.springframework.stereotype.Service;

@Service
public class AuditService {
    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void recordAssetChange(String actor, String sourceIp, String action, Long assetId, String details) {
        record(actor, sourceIp, action, "ASSET", assetId.toString(), "SUCCESS", details);
    }

    public void record(String actor, String sourceIp, String action, String resourceType,
                       String resourceId, String result, String details) {
        auditLogRepository.save(new AuditLog(actor, action, resourceType, resourceId,
                sourceIp, result, details));
    }
}
