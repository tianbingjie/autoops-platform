package com.company.ops.task.dto;

import com.company.ops.task.entity.AutomationJob;
import com.company.ops.task.entity.JobStatus;
import com.company.ops.task.entity.RiskLevel;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record JobResponse(Long id, String requestKey, Long templateId, String templateName,
                          String templateRevision, RiskLevel riskLevel, String applicant, String reason,
                          String ticketNo, Map<String, String> parameters, JobStatus status,
                          boolean approvalRequired, String approvedBy, String approvalComment,
                          Instant approvedAt, String runnerName, Instant leaseExpiresAt, Instant startedAt,
                          Instant finishedAt, Integer exitCode, String outputExcerpt, long version,
                          Instant createdAt, int maxConcurrency, int batchSize, String failurePolicy, int retryCount,
                          Long sourceScheduleId, List<JobTargetResponse> targets, List<HostResultResponse> hostResults) {
}
