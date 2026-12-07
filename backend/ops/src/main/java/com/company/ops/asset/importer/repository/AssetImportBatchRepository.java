package com.company.ops.asset.importer.repository;

import com.company.ops.asset.importer.entity.AssetImportBatch;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetImportBatchRepository extends JpaRepository<AssetImportBatch, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select batch from AssetImportBatch batch where batch.id = :id")
    Optional<AssetImportBatch> findLockedById(@Param("id") String id);
}
