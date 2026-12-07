package com.company.ops.task.repository;

import com.company.ops.task.entity.JobHostResult;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobHostResultRepository extends JpaRepository<JobHostResult, Long> {
    List<JobHostResult> findByJobIdOrderByAssetCode(Long jobId);
    void deleteByJobId(Long jobId);
}
