package com.company.ops.monitoring;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface AlertEventRepository extends JpaRepository<AlertEvent,Long>{
 Optional<AlertEvent> findFirstByRuleIdAndAssetIdAndStatusInOrderByPendingSinceDesc(Long ruleId,Long assetId,Collection<AlertStatus> statuses);
 @Query("select event from AlertEvent event where (:status is null or event.status=:status) and (:severity is null or event.severity=:severity) and (:assetId is null or event.assetId=:assetId)")
 Page<AlertEvent> search(@Param("status")AlertStatus status,@Param("severity")AlertSeverity severity,@Param("assetId")Long assetId,Pageable pageable);
}
