package com.company.ops.asset.dto;

import com.company.ops.asset.entity.Asset;
import com.company.ops.asset.entity.AssetCriticality;
import com.company.ops.asset.entity.AssetCredential;
import com.company.ops.asset.entity.AssetEnvironment;
import com.company.ops.asset.entity.AssetMonitorSnapshot;
import com.company.ops.asset.entity.AssetStatus;
import com.company.ops.asset.entity.SshAuthType;
import java.time.Instant;
import java.util.Set;

public record AssetResponse(
        Long id,
        String assetCode,
        String hostname,
        String managementIp,
        int sshPort,
        String osType,
        String osVersion,
        AssetEnvironment environment,
        AssetCriticality criticality,
        AssetStatus status,
        String businessUnit,
        String owner,
        String dataCenter,
        String zone,
        String description,
        Set<String> tags,
        boolean connectionConfigured,
        SshAuthType connectionAuthType,
        boolean monitoringEnabled,
        AssetMonitorResponse monitor,
        long version,
        Instant createdAt,
        Instant updatedAt
) {
    public static AssetResponse from(Asset asset) {
        return from(asset, null, null);
    }

    public static AssetResponse from(Asset asset, AssetCredential credential, AssetMonitorSnapshot snapshot) {
        return new AssetResponse(asset.getId(), asset.getAssetCode(), asset.getHostname(),
                asset.getManagementIp(), asset.getSshPort(), asset.getOsType(), asset.getOsVersion(),
                asset.getEnvironment(), asset.getCriticality(), asset.getStatus(), asset.getBusinessUnit(),
                asset.getOwner(), asset.getDataCenter(), asset.getZone(), asset.getDescription(),
                asset.getTags(), credential != null, credential == null ? null : credential.getAuthType(),
                credential != null && credential.isMonitoringEnabled(), AssetMonitorResponse.from(snapshot),
                asset.getVersion(), asset.getCreatedAt(), asset.getUpdatedAt());
    }
}
