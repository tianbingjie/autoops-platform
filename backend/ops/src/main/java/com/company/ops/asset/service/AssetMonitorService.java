package com.company.ops.asset.service;

import com.company.ops.asset.dto.AssetMonitorResponse;
import com.company.ops.asset.entity.Asset;
import com.company.ops.asset.entity.AssetMonitorRecord;
import com.company.ops.asset.entity.AssetMonitorSnapshot;
import com.company.ops.asset.entity.AssetStatus;
import com.company.ops.asset.repository.AssetCredentialRepository;
import com.company.ops.asset.repository.AssetMonitorRecordRepository;
import com.company.ops.asset.repository.AssetMonitorSnapshotRepository;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import com.company.ops.monitoring.AlertEvaluationService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssetMonitorService {
    private final AssetRepository assetRepository;
    private final AssetCredentialRepository credentialRepository;
    private final AssetMonitorSnapshotRepository snapshotRepository;
    private final AssetMonitorRecordRepository recordRepository;
    private final AssetConnectionService connectionService;
    private final SshAssetClient sshAssetClient;
    private final AuditService auditService;
    private final AlertEvaluationService alertEvaluationService;
    private final Executor executor;
    private final boolean enabled;
    private final int retentionDays;
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();

    public AssetMonitorService(AssetRepository assetRepository,
                               AssetCredentialRepository credentialRepository,
                               AssetMonitorSnapshotRepository snapshotRepository,
                               AssetMonitorRecordRepository recordRepository,
                               AssetConnectionService connectionService,
                               SshAssetClient sshAssetClient,
                               AuditService auditService,
                               AlertEvaluationService alertEvaluationService,
                               @Qualifier("assetMonitorExecutor") Executor executor,
                               @Value("${app.asset-monitor.enabled:true}") boolean enabled,
                               @Value("${app.asset-monitor.history-retention-days:30}") int retentionDays) {
        this.assetRepository = assetRepository;
        this.credentialRepository = credentialRepository;
        this.snapshotRepository = snapshotRepository;
        this.recordRepository = recordRepository;
        this.connectionService = connectionService;
        this.sshAssetClient = sshAssetClient;
        this.auditService = auditService;
        this.alertEvaluationService = alertEvaluationService;
        this.executor = executor;
        this.enabled = enabled;
        this.retentionDays = retentionDays;
    }

    public AssetMonitorResponse checkNow(Long assetId, String actor, String sourceIp) {
        Asset asset = findAsset(assetId);
        if (asset.getStatus() == AssetStatus.RETIRED) {
            throw new ApiException(HttpStatus.CONFLICT, "退役资产不能执行 SSH 检查");
        }
        AssetMonitorResponse response = perform(assetId);
        auditService.recordAssetChange(actor, sourceIp, "ASSET_SSH_TEST", assetId,
                "result=" + response.availabilityStatus());
        return response;
    }

    @Transactional(readOnly = true)
    public List<AssetMonitorResponse> history(Long assetId, int size) {
        findAsset(assetId);
        int limitedSize = Math.max(1, Math.min(size, 200));
        return recordRepository.findByAssetIdOrderByCheckedAtDesc(assetId, PageRequest.of(0, limitedSize))
                .stream().map(AssetMonitorResponse::from).toList();
    }

    @Scheduled(fixedDelayString = "${app.asset-monitor.scan-delay-millis:60000}",
            initialDelayString = "${app.asset-monitor.initial-delay-millis:30000}")
    public void scheduleChecks() {
        if (!enabled) {
            return;
        }
        credentialRepository.findMonitoredAssetIds().forEach(assetId -> {
            if (inFlight.add(assetId)) {
                executor.execute(() -> {
                    try {
                        Asset asset = findAsset(assetId);
                        if (asset.getStatus() != AssetStatus.RETIRED) {
                            perform(assetId);
                        }
                    } catch (RuntimeException ignored) {
                        // perform() already persists connection failures; unexpected errors retry next cycle.
                    } finally {
                        inFlight.remove(assetId);
                    }
                });
            }
        });
    }

    @Scheduled(cron = "0 15 2 * * *")
    @Transactional
    public void purgeHistory() {
        if (enabled) {
            recordRepository.deleteByCheckedAtBefore(Instant.now().minus(retentionDays, ChronoUnit.DAYS));
        }
    }

    private AssetMonitorResponse perform(Long assetId) {
        Asset asset = findAsset(assetId);
        SshProbeResult result;
        try {
            result = sshAssetClient.probe(connectionService.materialFor(assetId));
        } catch (RuntimeException exception) {
            result = SshProbeResult.unreachable("SSH 连接配置不可用");
        }
        AssetMonitorSnapshot snapshot = snapshotRepository.findByAssetId(assetId)
                .orElseGet(() -> new AssetMonitorSnapshot(asset));
        snapshot.apply(result.availabilityStatus(), result.checkedAt(), result.latencyMs(), result.loadOne(),
                result.memoryUsedPercent(), result.diskUsedPercent(), result.uptimeSeconds(), result.statusMessage());
        snapshotRepository.save(snapshot);
        recordRepository.save(new AssetMonitorRecord(asset, result.availabilityStatus(), result.checkedAt(),
                result.latencyMs(), result.loadOne(), result.memoryUsedPercent(), result.diskUsedPercent(),
                result.uptimeSeconds(), result.statusMessage()));
        alertEvaluationService.evaluate(asset, new AlertEvaluationService.SshProbeResultView(
                result.availabilityStatus(), result.checkedAt(), result.latencyMs(), result.loadOne(),
                result.memoryUsedPercent(), result.diskUsedPercent()));
        return AssetMonitorResponse.from(snapshot);
    }

    private Asset findAsset(Long assetId) {
        return assetRepository.findById(assetId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "资产不存在"));
    }
}
