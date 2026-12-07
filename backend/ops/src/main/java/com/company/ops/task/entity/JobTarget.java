package com.company.ops.task.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "job_targets")
public class JobTarget {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false)
    private AutomationJob job;
    @Column(name = "asset_id", nullable = false)
    private Long assetId;
    @Column(name = "asset_code", nullable = false, length = 64)
    private String assetCode;
    @Column(nullable = false, length = 253)
    private String hostname;
    @Column(name = "management_ip", nullable = false, length = 45)
    private String managementIp;
    @Column(name = "ssh_port", nullable = false)
    private int sshPort;

    protected JobTarget() {
    }

    public JobTarget(AutomationJob job, Long assetId, String assetCode, String hostname, String managementIp, int sshPort) {
        this.job = job; this.assetId = assetId; this.assetCode = assetCode; this.hostname = hostname;
        this.managementIp = managementIp; this.sshPort = sshPort;
    }

    public Long getId() { return id; }
    public Long getAssetId() { return assetId; }
    public String getAssetCode() { return assetCode; }
    public String getHostname() { return hostname; }
    public String getManagementIp() { return managementIp; }
    public int getSshPort() { return sshPort; }
}
