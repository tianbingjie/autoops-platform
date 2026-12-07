package com.company.ops.asset.service;

import com.company.ops.asset.entity.SshAuthType;

public record SshConnectionTarget(
        Long assetId,
        String host,
        int port,
        SshAuthType authType,
        String username,
        String secret,
        String privateKeyPassphrase,
        String hostKeyFingerprint
) {
}
