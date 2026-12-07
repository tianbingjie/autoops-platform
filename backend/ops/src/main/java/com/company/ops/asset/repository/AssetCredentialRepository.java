package com.company.ops.asset.repository;

import com.company.ops.asset.entity.AssetCredential;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetCredentialRepository extends JpaRepository<AssetCredential, Long> {
    @Query("select credential from AssetCredential credential where credential.asset.id = :assetId")
    Optional<AssetCredential> findByAssetId(@Param("assetId") Long assetId);

    @Query("select credential from AssetCredential credential where credential.asset.id in :assetIds")
    List<AssetCredential> findByAssetIdIn(@Param("assetIds") Collection<Long> assetIds);

    @org.springframework.data.jpa.repository.Modifying
    @Query("delete from AssetCredential credential where credential.asset.id = :assetId")
    void deleteByAssetId(@Param("assetId") Long assetId);

    @Query("select credential.asset.id from AssetCredential credential where credential.monitoringEnabled = true")
    List<Long> findMonitoredAssetIds();

    @Query("select credential.asset.id from AssetCredential credential where credential.asset.id in :assetIds")
    List<Long> findConfiguredAssetIds(@Param("assetIds") Collection<Long> assetIds);
}
