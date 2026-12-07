package com.company.ops.asset.service;

import com.company.ops.asset.dto.AssetResponse;
import com.company.ops.asset.dto.CreateAssetRequest;
import com.company.ops.asset.dto.UpdateAssetRequest;
import com.company.ops.asset.entity.Asset;
import com.company.ops.asset.entity.AssetEnvironment;
import com.company.ops.asset.entity.AssetStatus;
import com.company.ops.asset.entity.AssetAvailability;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.asset.repository.AssetCredentialRepository;
import com.company.ops.asset.repository.AssetMonitorSnapshotRepository;
import com.company.ops.asset.entity.AssetCredential;
import com.company.ops.asset.entity.AssetMonitorSnapshot;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.net.Inet6Address;
import java.net.InetAddress;
import com.company.ops.user.service.ResourceScopeService;

@Service
public class AssetService {
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "assetCode", "hostname", "managementIp", "environment", "criticality", "status",
            "businessUnit", "owner", "dataCenter", "createdAt", "updatedAt");
    private final AssetRepository assetRepository;
    private final AuditService auditService;
    private final ResourceScopeService resourceScopeService;
    private final AssetCredentialRepository credentialRepository;
    private final AssetMonitorSnapshotRepository monitorSnapshotRepository;

    public AssetService(AssetRepository assetRepository, AuditService auditService,
                        ResourceScopeService resourceScopeService,
                        AssetCredentialRepository credentialRepository,
                        AssetMonitorSnapshotRepository monitorSnapshotRepository) {
        this.assetRepository = assetRepository;
        this.auditService = auditService;
        this.resourceScopeService = resourceScopeService;
        this.credentialRepository = credentialRepository;
        this.monitorSnapshotRepository = monitorSnapshotRepository;
    }

    @Transactional
    public AssetResponse create(CreateAssetRequest request, String actor, String sourceIp) {
        String assetCode = request.assetCode().trim();
        String hostname = request.hostname().trim().toLowerCase();
        String managementIp = request.managementIp().trim();
        assertValidIp(managementIp);
        assertUniqueForCreate(assetCode, hostname, managementIp);

        Asset asset = new Asset(assetCode, hostname, managementIp, request.sshPort(), request.osType().trim(),
                trimToNull(request.osVersion()), request.environment(), request.criticality(), request.status(),
                request.businessUnit().trim(), request.owner().trim(), request.dataCenter().trim(),
                trimToNull(request.zone()), trimToNull(request.description()), normalizeTags(request.tags()));
        assetRepository.saveAndFlush(asset);
        auditService.recordAssetChange(actor, sourceIp, "ASSET_CREATE", asset.getId(),
                "assetCode=" + asset.getAssetCode() + ", hostname=" + asset.getHostname());
        return AssetResponse.from(asset);
    }

    @Transactional(readOnly = true)
    public AssetResponse get(Long id, String actor, boolean unrestricted) {
        Asset asset = requireAllowed(id, actor, unrestricted);
        return enriched(asset);
    }

    @Transactional(readOnly = true)
    public Page<AssetResponse> list(String keyword, AssetEnvironment environment, AssetStatus status,
                                    AssetAvailability availability,
                                    String businessUnit, String tag, Pageable pageable, String actor, boolean unrestricted) {
        assertAllowedSort(pageable);
        ResourceScopeService.ScopeGrant grant=resourceScopeService.grant(actor,unrestricted);
        Page<Asset> assets = assetRepository.search(trimToNull(keyword), environment, status, availability,
                trimToNull(businessUnit), trimToNull(tag), grant.unrestricted(), !grant.businessUnits().isEmpty(),
                nonEmptyStrings(grant.businessUnits()), !grant.environments().isEmpty(), nonEmptyEnvironments(grant.environments()),
                !grant.tags().isEmpty(), nonEmptyStrings(grant.tags()), pageable);
        List<Long> ids = assets.getContent().stream().map(Asset::getId).toList();
        Map<Long, AssetCredential> credentials = ids.isEmpty() ? Map.of() : credentialRepository.findByAssetIdIn(ids)
                .stream().collect(Collectors.toMap(AssetCredential::getAssetId, Function.identity()));
        Map<Long, AssetMonitorSnapshot> snapshots = ids.isEmpty() ? Map.of() : monitorSnapshotRepository.findByAssetIdIn(ids)
                .stream().collect(Collectors.toMap(AssetMonitorSnapshot::getAssetId, Function.identity()));
        return assets.map(asset -> AssetResponse.from(asset, credentials.get(asset.getId()), snapshots.get(asset.getId())));
    }

    @Transactional
    public AssetResponse update(Long id, UpdateAssetRequest request, String actor, String sourceIp, boolean unrestricted) {
        Asset asset = requireAllowed(id, actor, unrestricted);
        assertVersion(asset, request.version());
        String hostname = request.hostname().trim().toLowerCase();
        String managementIp = request.managementIp().trim();
        assertValidIp(managementIp);
        assertUniqueForUpdate(id, hostname, managementIp);

        asset.update(hostname, managementIp, request.sshPort(), request.osType().trim(),
                trimToNull(request.osVersion()), request.environment(), request.criticality(),
                request.businessUnit().trim(), request.owner().trim(), request.dataCenter().trim(),
                trimToNull(request.zone()), trimToNull(request.description()), normalizeTags(request.tags()));
        assetRepository.flush();
        auditService.recordAssetChange(actor, sourceIp, "ASSET_UPDATE", id,
                "assetCode=" + asset.getAssetCode() + ", version=" + asset.getVersion());
        return enriched(asset);
    }

    @Transactional
    public AssetResponse changeStatus(Long id, AssetStatus target, long version, String actor, String sourceIp,
                                      boolean unrestricted) {
        Asset asset = requireAllowed(id, actor, unrestricted);
        assertVersion(asset, version);
        AssetStatus previous = asset.getStatus();
        if (!previous.canTransitionTo(target)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "资产状态不能从 " + previous + " 变更为 " + target);
        }
        asset.changeStatus(target);
        assetRepository.flush();
        auditService.recordAssetChange(actor, sourceIp, "ASSET_STATUS_CHANGE", id,
                "status=" + previous + "->" + target + ", version=" + asset.getVersion());
        return enriched(asset);
    }

    @Transactional(readOnly = true)
    public Asset requireAllowed(Long id, String actor, boolean unrestricted) {
        Asset asset = findEntity(id);
        resourceScopeService.assertAssetAllowed(actor, unrestricted, asset);
        return asset;
    }

    private AssetResponse enriched(Asset asset) {
        AssetCredential credential = credentialRepository.findByAssetId(asset.getId()).orElse(null);
        AssetMonitorSnapshot snapshot = monitorSnapshotRepository.findByAssetId(asset.getId()).orElse(null);
        return AssetResponse.from(asset, credential, snapshot);
    }

    private Asset findEntity(Long id) {
        return assetRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "资产不存在"));
    }

    private void assertUniqueForCreate(String assetCode, String hostname, String managementIp) {
        if (assetRepository.existsByAssetCode(assetCode)) {
            throw new ApiException(HttpStatus.CONFLICT, "资产编号已存在");
        }
        if (assetRepository.existsByHostname(hostname)) {
            throw new ApiException(HttpStatus.CONFLICT, "主机名已存在");
        }
        if (assetRepository.existsByManagementIp(managementIp)) {
            throw new ApiException(HttpStatus.CONFLICT, "管理 IP 已存在");
        }
    }

    private void assertUniqueForUpdate(Long id, String hostname, String managementIp) {
        if (assetRepository.existsByHostnameAndIdNot(hostname, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "主机名已存在");
        }
        if (assetRepository.existsByManagementIpAndIdNot(managementIp, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "管理 IP 已存在");
        }
    }

    private void assertVersion(Asset asset, long suppliedVersion) {
        if (asset.getVersion() != suppliedVersion) {
            throw new ApiException(HttpStatus.CONFLICT, "资产已被其他用户修改，请刷新后重试");
        }
    }

    private void assertAllowedSort(Pageable pageable) {
        pageable.getSort().forEach(order -> {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "不支持按字段 " + order.getProperty() + " 排序");
            }
        });
    }

    private void assertValidIp(String value) {
        if (value.contains(":")) {
            try {
                if (!(InetAddress.getByName(value) instanceof Inet6Address)) {
                    throw new IllegalArgumentException();
                }
            } catch (Exception exception) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "管理 IP 格式不正确");
            }
            return;
        }
        String[] octets = value.split("\\.", -1);
        if (octets.length != 4) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "管理 IP 格式不正确");
        }
        try {
            for (String octet : octets) {
                if (octet.isEmpty() || Integer.parseInt(octet) > 255) {
                    throw new NumberFormatException();
                }
            }
        } catch (NumberFormatException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "管理 IP 格式不正确");
        }
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private Set<String> normalizeTags(Set<String> tags) {
        if (tags == null) {
            return Set.of();
        }
        return tags.stream().map(String::trim).collect(java.util.stream.Collectors.toCollection(java.util.TreeSet::new));
    }
    private Set<String> nonEmptyStrings(Set<String> values){return values.isEmpty()?Set.of("__NO_SCOPE__"):values;}
    private Set<AssetEnvironment> nonEmptyEnvironments(Set<AssetEnvironment> values){return values.isEmpty()?Set.of(AssetEnvironment.DEVELOPMENT):values;}
}
