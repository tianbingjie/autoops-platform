package com.company.ops.task.dto;

import com.company.ops.task.entity.JobTarget;

public record JobTargetResponse(Long assetId, String assetCode, String hostname, String managementIp, int sshPort) {
    public static JobTargetResponse from(JobTarget target) {
        return new JobTargetResponse(target.getAssetId(), target.getAssetCode(), target.getHostname(),
                target.getManagementIp(), target.getSshPort());
    }
}
