package com.company.ops.asset.repository;

import com.company.ops.asset.entity.Asset;
import com.company.ops.asset.entity.AssetEnvironment;
import com.company.ops.asset.entity.AssetStatus;
import com.company.ops.asset.entity.AssetAvailability;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetRepository extends JpaRepository<Asset, Long> {
    boolean existsByAssetCode(String assetCode);
    boolean existsByHostname(String hostname);
    boolean existsByManagementIp(String managementIp);
    boolean existsByHostnameAndIdNot(String hostname, Long id);
    boolean existsByManagementIpAndIdNot(String managementIp, Long id);

    @Query("""
            select asset from Asset asset
            where (:keyword is null
                or lower(asset.assetCode) like lower(concat('%', :keyword, '%'))
                or lower(asset.hostname) like lower(concat('%', :keyword, '%'))
                or asset.managementIp like concat('%', :keyword, '%'))
              and (:environment is null or asset.environment = :environment)
              and (:status is null or asset.status = :status)
              and (:availability is null or exists (select monitor from AssetMonitorSnapshot monitor
                                                    where monitor.asset.id = asset.id
                                                      and monitor.availabilityStatus = :availability))
              and (:businessUnit is null or asset.businessUnit = :businessUnit)
              and (:tag is null or exists (select tag from Asset taggedAsset join taggedAsset.tags tag
                                           where taggedAsset.id = asset.id and tag = :tag))
              and (:unrestricted = true
                   or (:hasBusinessScopes = true and asset.businessUnit in :scopeBusinessUnits)
                   or (:hasEnvironmentScopes = true and asset.environment in :scopeEnvironments)
                   or (:hasTagScopes = true and exists (select scopeTag from Asset scopedAsset join scopedAsset.tags scopeTag
                                                        where scopedAsset.id = asset.id and scopeTag in :scopeTags)))
            """)
    Page<Asset> search(@Param("keyword") String keyword,
                       @Param("environment") AssetEnvironment environment,
                       @Param("status") AssetStatus status,
                       @Param("availability") AssetAvailability availability,
                       @Param("businessUnit") String businessUnit,
                       @Param("tag") String tag,
                       @Param("unrestricted") boolean unrestricted,
                       @Param("hasBusinessScopes") boolean hasBusinessScopes,
                       @Param("scopeBusinessUnits") java.util.Set<String> scopeBusinessUnits,
                       @Param("hasEnvironmentScopes") boolean hasEnvironmentScopes,
                       @Param("scopeEnvironments") java.util.Set<AssetEnvironment> scopeEnvironments,
                       @Param("hasTagScopes") boolean hasTagScopes,
                       @Param("scopeTags") java.util.Set<String> scopeTags,
                       Pageable pageable);
}
