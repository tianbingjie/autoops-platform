package com.company.ops.asset.service;

import com.company.ops.asset.dto.SshConsoleCommandOption;
import com.company.ops.asset.dto.SshConsoleCommandResponse;
import com.company.ops.asset.entity.Asset;
import com.company.ops.asset.entity.AssetStatus;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class SshConsoleService {
    private final AssetRepository assetRepository;
    private final AssetConnectionService connectionService;
    private final SshAssetClient sshAssetClient;
    private final SshCommandPolicy commandPolicy;
    private final AuditService auditService;

    public SshConsoleService(AssetRepository assetRepository, AssetConnectionService connectionService,
                             SshAssetClient sshAssetClient, SshCommandPolicy commandPolicy,
                             AuditService auditService) {
        this.assetRepository = assetRepository;
        this.connectionService = connectionService;
        this.sshAssetClient = sshAssetClient;
        this.commandPolicy = commandPolicy;
        this.auditService = auditService;
    }

    public List<SshConsoleCommandOption> commands(Long assetId) {
        assertUsableAsset(assetId);
        connectionService.get(assetId);
        return commandPolicy.catalog();
    }

    public SshConsoleCommandResponse execute(Long assetId, String command, String actor, String sourceIp) {
        assertUsableAsset(assetId);
        SshCommandPolicy.ResolvedCommand resolved;
        try {
            resolved = commandPolicy.resolve(command);
        } catch (ApiException exception) {
            auditService.record(actor, sourceIp, "ASSET_SSH_CONSOLE_REJECT", "ASSET", assetId.toString(),
                    "FAILED", "command rejected by allowlist");
            throw exception;
        }

        try {
            SshCommandExecution execution = sshAssetClient.executeCommand(
                    connectionService.materialFor(assetId), resolved.remoteCommand());
            auditService.record(actor, sourceIp, "ASSET_SSH_CONSOLE_EXECUTE", "ASSET", assetId.toString(),
                    execution.exitCode() == 0 ? "SUCCESS" : "FAILED",
                    "command=" + resolved.displayCommand() + ", exitCode=" + execution.exitCode()
                            + ", durationMs=" + execution.durationMs() + ", truncated=" + execution.truncated());
            return new SshConsoleCommandResponse(resolved.displayCommand(), execution.output(),
                    execution.errorOutput(), execution.exitCode(), execution.durationMs(), execution.executedAt(),
                    execution.truncated());
        } catch (SshAssetClient.SshConnectionException exception) {
            auditService.record(actor, sourceIp, "ASSET_SSH_CONSOLE_EXECUTE", "ASSET", assetId.toString(),
                    "FAILED", "command=" + resolved.displayCommand() + ", connection failed");
            throw new ApiException(HttpStatus.BAD_GATEWAY, exception.getMessage());
        }
    }

    private Asset assertUsableAsset(Long assetId) {
        Asset asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "资产不存在"));
        if (asset.getStatus() == AssetStatus.RETIRED) {
            throw new ApiException(HttpStatus.CONFLICT, "退役资产不能使用 SSH 控制台");
        }
        return asset;
    }
}
