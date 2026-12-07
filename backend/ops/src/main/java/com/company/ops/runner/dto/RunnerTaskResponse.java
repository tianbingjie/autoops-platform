package com.company.ops.runner.dto;

import com.company.ops.task.dto.JobTargetResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record RunnerTaskResponse(Long jobId, String leaseToken, Instant leaseExpiresAt,
                                 String playbookPath, String gitRevision, Map<String, String> parameters,
                                 int maxConcurrency, int batchSize, String failurePolicy, int retryCount,
                                 List<JobTargetResponse> targets) {
    public RunnerTaskResponse(Long jobId, String leaseToken, Instant leaseExpiresAt,
                              String playbookPath, String gitRevision, Map<String, String> parameters,
                              List<JobTargetResponse> targets) {
        this(jobId, leaseToken, leaseExpiresAt, playbookPath, gitRevision, parameters,
                20, 20, "STOP", 0, targets);
    }
    @Override
    public String toString() {
        return "RunnerTaskResponse[jobId=" + jobId + ", leaseToken=***, leaseExpiresAt=" + leaseExpiresAt
                + ", playbookPath=" + playbookPath + ", gitRevision=" + gitRevision
                + ", parameters=***, maxConcurrency=" + maxConcurrency + ", batchSize=" + batchSize
                + ", failurePolicy=" + failurePolicy + ", retryCount=" + retryCount + ", targets=" + targets + "]";
    }
}
