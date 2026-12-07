package com.company.ops.runner.dto;

import com.company.ops.runner.entity.Runner;
import com.company.ops.runner.entity.RunnerStatus;
import java.time.Instant;

public record RunnerResponse(Long id, String name, String poolName, RunnerStatus status,
                             Instant lastSeenAt, Instant createdAt) {
    public static RunnerResponse from(Runner runner) {
        return new RunnerResponse(runner.getId(), runner.getName(), runner.getPoolName(), runner.getStatus(),
                runner.getLastSeenAt(), runner.getCreatedAt());
    }
}
