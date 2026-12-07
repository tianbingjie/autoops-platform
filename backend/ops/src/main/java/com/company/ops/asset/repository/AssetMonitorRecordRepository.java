package com.company.ops.asset.repository;

import com.company.ops.asset.entity.AssetMonitorRecord;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetMonitorRecordRepository extends JpaRepository<AssetMonitorRecord, Long> {
    @Query("select record from AssetMonitorRecord record where record.asset.id = :assetId order by record.checkedAt desc")
    List<AssetMonitorRecord> findByAssetIdOrderByCheckedAtDesc(@Param("assetId") Long assetId, Pageable pageable);
    long deleteByCheckedAtBefore(Instant cutoff);
}
