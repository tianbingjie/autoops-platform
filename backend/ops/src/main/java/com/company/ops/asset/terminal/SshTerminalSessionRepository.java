package com.company.ops.asset.terminal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SshTerminalSessionRepository extends JpaRepository<SshTerminalSession, String> {
    @Query("""
            select session from SshTerminalSession session
            where (:status is null or session.status = :status)
              and (:actor is null or session.actor = :actor)
              and (:assetId is null or session.assetId = :assetId)
            """)
    Page<SshTerminalSession> search(@Param("status") TerminalSessionStatus status,
                                    @Param("actor") String actor,
                                    @Param("assetId") Long assetId,
                                    Pageable pageable);
}
