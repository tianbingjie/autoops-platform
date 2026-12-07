package com.company.ops.task.entity;

import com.company.ops.runner.entity.Runner;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "automation_jobs")
public class AutomationJob {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "request_key", nullable = false, unique = true, length = 64)
    private String requestKey;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "template_id", nullable = false)
    private JobTemplate template;
    @Column(nullable = false, length = 50)
    private String applicant;
    @Column(nullable = false, length = 500)
    private String reason;
    @Column(name = "ticket_no", length = 100)
    private String ticketNo;
    @Column(name = "parameters_json", nullable = false, length = 4000)
    private String parametersJson;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private JobStatus status;
    @Column(name = "approval_required", nullable = false)
    private boolean approvalRequired;
    @Column(name = "approved_by", length = 50)
    private String approvedBy;
    @Column(name = "approval_comment", length = 500)
    private String approvalComment;
    @Column(name = "approved_at")
    private Instant approvedAt;
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "runner_id")
    private Runner runner;
    @Column(name = "lease_token_hash", length = 64)
    private String leaseTokenHash;
    @Column(name = "lease_expires_at")
    private Instant leaseExpiresAt;
    @Column(name = "started_at")
    private Instant startedAt;
    @Column(name = "finished_at")
    private Instant finishedAt;
    @Column(name = "exit_code")
    private Integer exitCode;
    @Column(name = "output_excerpt", length = 4000)
    private String outputExcerpt;
    @Column(name = "max_concurrency", nullable = false)
    private int maxConcurrency = 20;
    @Column(name = "batch_size", nullable = false)
    private int batchSize = 20;
    @Column(name = "failure_policy", nullable = false, length = 20)
    private String failurePolicy = "STOP";
    @Column(name = "retry_count", nullable = false)
    private int retryCount;
    @Column(name = "source_schedule_id")
    private Long sourceScheduleId;
    @Version
    @Column(nullable = false)
    private long version;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AutomationJob() {
    }

    public AutomationJob(String requestKey, JobTemplate template, String applicant, String reason,
                         String ticketNo, String parametersJson, boolean approvalRequired) {
        this.requestKey = requestKey;
        this.template = template;
        this.applicant = applicant;
        this.reason = reason;
        this.ticketNo = ticketNo;
        this.parametersJson = parametersJson;
        this.approvalRequired = approvalRequired;
        this.status = approvalRequired ? JobStatus.PENDING_APPROVAL : JobStatus.APPROVED;
    }

    @PrePersist void onCreate() { createdAt = Instant.now(); }

    public void approve(String approver, String comment) {
        approvedBy = approver; approvalComment = comment; approvedAt = Instant.now(); status = JobStatus.APPROVED;
    }
    public void reject(String approver, String comment) {
        approvedBy = approver; approvalComment = comment; approvedAt = Instant.now(); status = JobStatus.REJECTED; finishedAt = approvedAt;
    }
    public void queue() { status = JobStatus.QUEUED; }
    public void lease(Runner runner, String leaseTokenHash, Instant expiresAt) {
        this.runner = runner; this.leaseTokenHash = leaseTokenHash; this.leaseExpiresAt = expiresAt;
        this.startedAt = Instant.now(); this.status = JobStatus.RUNNING;
    }
    public void requestCancel() { status = status == JobStatus.RUNNING ? JobStatus.CANCEL_REQUESTED : JobStatus.CANCELED; if (status == JobStatus.CANCELED) finishedAt = Instant.now(); }
    public void renewLease(Instant expiresAt) {
        if (status == JobStatus.RUNNING || status == JobStatus.CANCEL_REQUESTED) this.leaseExpiresAt = expiresAt;
    }
    public void finish(JobStatus finalStatus, Integer exitCode, String outputExcerpt) {
        if (finalStatus != JobStatus.SUCCEEDED && finalStatus != JobStatus.PARTIAL && finalStatus != JobStatus.FAILED) {
            throw new IllegalArgumentException("invalid finished job status: " + finalStatus);
        }
        this.exitCode = exitCode; this.outputExcerpt = outputExcerpt;
        this.status = finalStatus; this.finishedAt = Instant.now();
    }
    public void canceled(String outputExcerpt) { this.outputExcerpt = outputExcerpt; status = JobStatus.CANCELED; finishedAt = Instant.now(); }
    public void timedOut() { status = JobStatus.TIMED_OUT; finishedAt = Instant.now(); }
    public void configureExecutionPolicy(int maxConcurrency, int batchSize, String failurePolicy,
                                         int retryCount, Long sourceScheduleId) {
        this.maxConcurrency = maxConcurrency; this.batchSize = batchSize; this.failurePolicy = failurePolicy;
        this.retryCount = retryCount; this.sourceScheduleId = sourceScheduleId;
    }

    public Long getId() { return id; }
    public String getRequestKey() { return requestKey; }
    public JobTemplate getTemplate() { return template; }
    public String getApplicant() { return applicant; }
    public String getReason() { return reason; }
    public String getTicketNo() { return ticketNo; }
    public String getParametersJson() { return parametersJson; }
    public JobStatus getStatus() { return status; }
    public boolean isApprovalRequired() { return approvalRequired; }
    public String getApprovedBy() { return approvedBy; }
    public String getApprovalComment() { return approvalComment; }
    public Instant getApprovedAt() { return approvedAt; }
    public Runner getRunner() { return runner; }
    public String getLeaseTokenHash() { return leaseTokenHash; }
    public Instant getLeaseExpiresAt() { return leaseExpiresAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public Integer getExitCode() { return exitCode; }
    public String getOutputExcerpt() { return outputExcerpt; }
    public int getMaxConcurrency() { return maxConcurrency; }
    public int getBatchSize() { return batchSize; }
    public String getFailurePolicy() { return failurePolicy; }
    public int getRetryCount() { return retryCount; }
    public Long getSourceScheduleId() { return sourceScheduleId; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
}
