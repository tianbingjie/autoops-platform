package com.company.ops.asset.dto;

import com.company.ops.asset.entity.AssetCredential;
import com.company.ops.asset.entity.SshAuthType;
import java.time.Instant;

public record AssetConnectionResponse(
        Long assetId,
        SshAuthType authType,
        String username,
        boolean secretConfigured,
        boolean passphraseConfigured,
        String hostKeyFingerprint,
        boolean monitoringEnabled,
        long version,
        Instant updatedAt
) {
    public static AssetConnectionResponse from(AssetCredential credential) {
        return new AssetConnectionResponse(credential.getAssetId(), credential.getAuthType(),
                credential.getUsername(), true, credential.getEncryptedPassphrase() != null,
                credential.getHostKeyFingerprint(), credential.isMonitoringEnabled(),
                credential.getVersion(), credential.getUpdatedAt());
    }
}
