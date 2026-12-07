package com.company.ops.asset.service;

import com.company.ops.asset.dto.AssetConnectionRequest;
import com.company.ops.asset.dto.AssetConnectionResponse;
import com.company.ops.asset.dto.SshHostKeyResponse;
import com.company.ops.asset.entity.Asset;
import com.company.ops.asset.entity.AssetCredential;
import com.company.ops.asset.entity.SshAuthType;
import com.company.ops.asset.repository.AssetCredentialRepository;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import java.net.InetAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssetConnectionService {
    private final AssetRepository assetRepository;
    private final AssetCredentialRepository credentialRepository;
    private final CredentialCipherService cipherService;
    private final SshAssetClient sshAssetClient;
    private final AuditService auditService;
    private final boolean allowLoopback;

    public AssetConnectionService(AssetRepository assetRepository,
                                  AssetCredentialRepository credentialRepository,
                                  CredentialCipherService cipherService,
                                  SshAssetClient sshAssetClient,
                                  AuditService auditService,
                                  @Value("${app.asset-monitor.allow-loopback:false}") boolean allowLoopback) {
        this.assetRepository = assetRepository;
        this.credentialRepository = credentialRepository;
        this.cipherService = cipherService;
        this.sshAssetClient = sshAssetClient;
        this.auditService = auditService;
        this.allowLoopback = allowLoopback;
    }

    @Transactional(readOnly = true)
    public AssetConnectionResponse get(Long assetId) {
        return AssetConnectionResponse.from(findCredential(assetId));
    }

    @Transactional
    public AssetConnectionResponse save(Long assetId, AssetConnectionRequest request,
                                        String actor, String sourceIp) {
        Asset asset = findAsset(assetId);
        AssetCredential existing = credentialRepository.findByAssetId(assetId).orElse(null);
        if (existing != null && request.version() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "更新 SSH 连接配置时必须提供版本号");
        }
        if (existing != null && request.version() != null && existing.getVersion() != request.version()) {
            throw new ApiException(HttpStatus.CONFLICT, "SSH 连接配置已被其他用户修改，请刷新后重试");
        }
        if (existing == null && request.version() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "SSH 连接配置不存在，请刷新后重试");
        }

        String encryptedSecret = resolveSecret(assetId, request, existing);
        String encryptedPassphrase = resolvePassphrase(assetId, request, existing);
        String fingerprint = request.hostKeyFingerprint().trim();
        AssetCredential credential;
        if (existing == null) {
            credential = new AssetCredential(asset, request.authType(), request.username().trim(), encryptedSecret,
                    encryptedPassphrase, fingerprint, request.monitoringEnabled());
        } else {
            existing.update(request.authType(), request.username().trim(), encryptedSecret,
                    encryptedPassphrase, fingerprint, request.monitoringEnabled());
            credential = existing;
        }
        credentialRepository.saveAndFlush(credential);
        auditService.recordAssetChange(actor, sourceIp, "ASSET_SSH_CONFIG_UPDATE", assetId,
                "authType=" + credential.getAuthType() + ", monitoringEnabled=" + credential.isMonitoringEnabled());
        return AssetConnectionResponse.from(credential);
    }

    @Transactional
    public void delete(Long assetId, String actor, String sourceIp) {
        if (credentialRepository.findByAssetId(assetId).isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "资产尚未配置 SSH 连接");
        }
        credentialRepository.deleteByAssetId(assetId);
        auditService.recordAssetChange(actor, sourceIp, "ASSET_SSH_CONFIG_DELETE", assetId,
                "SSH 连接配置已删除");
    }

    @Transactional(readOnly = true)
    public SshConnectionTarget materialFor(Long assetId) {
        Asset asset = findAsset(assetId);
        AssetCredential credential = findCredential(assetId);
        assertConnectableAddress(asset.getManagementIp());
        return new SshConnectionTarget(assetId, asset.getManagementIp(), asset.getSshPort(),
                credential.getAuthType(), credential.getUsername(),
                cipherService.decrypt(credential.getEncryptedSecret(), secretAad(assetId)),
                cipherService.decrypt(credential.getEncryptedPassphrase(), passphraseAad(assetId)),
                credential.getHostKeyFingerprint());
    }

    @Transactional(readOnly = true)
    public SshHostKeyResponse scanHostKey(Long assetId) {
        Asset asset = findAsset(assetId);
        assertConnectableAddress(asset.getManagementIp());
        try {
            return sshAssetClient.scanHostKey(asset.getManagementIp(), asset.getSshPort());
        } catch (SshAssetClient.SshConnectionException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, exception.getMessage());
        }
    }

    private String resolveSecret(Long assetId, AssetConnectionRequest request, AssetCredential existing) {
        String supplied = request.authType() == SshAuthType.PASSWORD ? request.password() : request.privateKey();
        if (supplied == null || supplied.isBlank()) {
            if (existing != null && existing.getAuthType() == request.authType()) {
                return existing.getEncryptedSecret();
            }
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    request.authType() == SshAuthType.PASSWORD ? "必须填写 SSH 密码" : "必须填写 SSH 私钥");
        }
        if (request.authType() == SshAuthType.PRIVATE_KEY &&
                (!supplied.contains("-----BEGIN") || !supplied.contains("PRIVATE KEY-----"))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SSH 私钥必须是 PEM/OpenSSH 格式");
        }
        return cipherService.encrypt(supplied, secretAad(assetId));
    }

    private String resolvePassphrase(Long assetId, AssetConnectionRequest request, AssetCredential existing) {
        if (request.authType() == SshAuthType.PASSWORD) {
            return null;
        }
        if (request.privateKeyPassphrase() != null && !request.privateKeyPassphrase().isBlank()) {
            return cipherService.encrypt(request.privateKeyPassphrase(), passphraseAad(assetId));
        }
        if (existing != null && existing.getAuthType() == SshAuthType.PRIVATE_KEY) {
            return existing.getEncryptedPassphrase();
        }
        return null;
    }

    private AssetCredential findCredential(Long assetId) {
        return credentialRepository.findByAssetId(assetId)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "资产尚未配置 SSH 连接"));
    }

    private Asset findAsset(Long assetId) {
        return assetRepository.findById(assetId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "资产不存在"));
    }

    private void assertConnectableAddress(String address) {
        try {
            InetAddress ip = InetAddress.getByName(address);
            boolean prohibited = ip.isAnyLocalAddress() || ip.isLinkLocalAddress() || ip.isMulticastAddress()
                    || (!allowLoopback && ip.isLoopbackAddress());
            if (prohibited) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "该管理 IP 不允许发起 SSH 连接");
            }
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "管理 IP 格式不正确");
        }
    }

    private String secretAad(Long assetId) { return "asset:" + assetId + ":ssh-secret"; }
    private String passphraseAad(Long assetId) { return "asset:" + assetId + ":ssh-passphrase"; }
}
