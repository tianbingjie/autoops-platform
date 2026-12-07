package com.company.ops.task.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "job_templates")
public class JobTemplate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 100)
    private String name;
    @Column(nullable = false, length = 500)
    private String description;
    @Column(name = "playbook_path", nullable = false, length = 255)
    private String playbookPath;
    @Column(name = "git_revision", nullable = false, length = 64)
    private String gitRevision;
    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", nullable = false, length = 20)
    private RiskLevel riskLevel;
    @Column(name = "requires_approval", nullable = false)
    private boolean requiresApproval;
    @Column(name = "allowed_parameters", nullable = false, length = 1000)
    private String allowedParameters;
    @Column(nullable = false)
    private boolean enabled;
    @Column(name = "created_by", nullable = false, length = 50)
    private String createdBy;
    @Version
    @Column(nullable = false)
    private long version;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected JobTemplate() {
    }

    public JobTemplate(String name, String description, String playbookPath, String gitRevision,
                       RiskLevel riskLevel, boolean requiresApproval, String allowedParameters, String createdBy) {
        this.name = name;
        this.description = description;
        this.playbookPath = playbookPath;
        this.gitRevision = gitRevision;
        this.riskLevel = riskLevel;
        this.requiresApproval = requiresApproval;
        this.allowedParameters = allowedParameters;
        this.createdBy = createdBy;
        this.enabled = true;
    }

    @PrePersist void onCreate() { createdAt = Instant.now(); updatedAt = createdAt; }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getPlaybookPath() { return playbookPath; }
    public String getGitRevision() { return gitRevision; }
    public RiskLevel getRiskLevel() { return riskLevel; }
    public boolean isRequiresApproval() { return requiresApproval; }
    public String getAllowedParameters() { return allowedParameters; }
    public boolean isEnabled() { return enabled; }
    public String getCreatedBy() { return createdBy; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
}
