package com.company.ops.task.repository;

import com.company.ops.task.entity.AutomationJob;
import com.company.ops.task.entity.JobStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AutomationJobRepository extends JpaRepository<AutomationJob, Long> {
    Optional<AutomationJob> findByRequestKey(String requestKey);

    @Query("select job from AutomationJob job where (:status is null or job.status = :status) and (:applicant is null or job.applicant = :applicant)")
    Page<AutomationJob> search(@Param("status") JobStatus status, @Param("applicant") String applicant, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select job from AutomationJob job where job.id = :id")
    Optional<AutomationJob> findLockedById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select job from AutomationJob job where job.status = com.company.ops.task.entity.JobStatus.QUEUED order by job.createdAt")
    List<AutomationJob> findQueuedForUpdate(Pageable pageable);

    List<AutomationJob> findByStatusInAndLeaseExpiresAtBefore(List<JobStatus> statuses, Instant deadline);
}
