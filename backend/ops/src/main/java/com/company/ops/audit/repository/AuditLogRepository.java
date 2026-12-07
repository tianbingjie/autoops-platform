package com.company.ops.audit.repository;

import com.company.ops.audit.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    @Query("""
            select log from AuditLog log
            where (:actor is null or log.actor = :actor)
              and (:action is null or log.action = :action)
              and (:resourceType is null or log.resourceType = :resourceType)
              and (:fromTime is null or log.createdAt >= :fromTime)
              and (:toTime is null or log.createdAt <= :toTime)
            """)
    Page<AuditLog> search(@Param("actor") String actor, @Param("action") String action,
                          @Param("resourceType") String resourceType,
                          @Param("fromTime") Instant fromTime, @Param("toTime") Instant toTime,
                          Pageable pageable);
}
