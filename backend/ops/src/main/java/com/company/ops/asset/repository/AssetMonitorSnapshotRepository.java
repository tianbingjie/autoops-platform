package com.company.ops.asset.repository;

import com.company.ops.asset.entity.AssetMonitorSnapshot;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetMonitorSnapshotRepository extends JpaRepository<AssetMonitorSnapshot, Long> {
    @Query("select snapshot from AssetMonitorSnapshot snapshot where snapshot.asset.id = :assetId")
    Optional<AssetMonitorSnapshot> findByAssetId(@Param("assetId") Long assetId);

    @Query("select snapshot from AssetMonitorSnapshot snapshot where snapshot.asset.id in :assetIds")
    List<AssetMonitorSnapshot> findByAssetIdIn(@Param("assetIds") Collection<Long> assetIds);
}
