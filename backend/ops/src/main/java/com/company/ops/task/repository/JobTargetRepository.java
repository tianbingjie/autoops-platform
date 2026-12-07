package com.company.ops.task.repository;

import com.company.ops.task.entity.JobTarget;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobTargetRepository extends JpaRepository<JobTarget, Long> {
    List<JobTarget> findByJobIdOrderByAssetCode(Long jobId);
    long countByJobId(Long jobId);
}
