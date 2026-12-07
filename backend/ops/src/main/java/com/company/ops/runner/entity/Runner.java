package com.company.ops.runner.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "job_runners")
public class Runner {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 80)
    private String name;
    @Column(name = "pool_name", nullable = false, length = 80)
    private String poolName;
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RunnerStatus status;
    @Column(name = "last_seen_at")
    private Instant lastSeenAt;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Runner() {
    }

    public Runner(String name, String poolName, String tokenHash) {
        this.name = name;
        this.poolName = poolName;
        this.tokenHash = tokenHash;
        this.status = RunnerStatus.ACTIVE;
    }

    @PrePersist void onCreate() { createdAt = Instant.now(); }
    public void heartbeat() { lastSeenAt = Instant.now(); }
    public void disable() { status = RunnerStatus.DISABLED; }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getPoolName() { return poolName; }
    public String getTokenHash() { return tokenHash; }
    public RunnerStatus getStatus() { return status; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public Instant getCreatedAt() { return createdAt; }
}
