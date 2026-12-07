package com.company.ops.task.entity;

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
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "job_host_results")
public class JobHostResult {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false)
    private AutomationJob job;
    @Column(name = "asset_code", nullable = false, length = 64)
    private String assetCode;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HostResultStatus status;
    @Column(nullable = false)
    private boolean changed;
    @Column(length = 2000)
    private String summary;
    @Column(name = "finished_at", nullable = false)
    private Instant finishedAt;

    protected JobHostResult() {
    }

    public JobHostResult(AutomationJob job, String assetCode, HostResultStatus status, boolean changed, String summary) {
        this.job = job; this.assetCode = assetCode; this.status = status; this.changed = changed;
        this.summary = summary; this.finishedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getAssetCode() { return assetCode; }
    public HostResultStatus getStatus() { return status; }
    public boolean isChanged() { return changed; }
    public String getSummary() { return summary; }
    public Instant getFinishedAt() { return finishedAt; }
}
