package com.company.ops.asset.entity;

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
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "cmdb_assets", uniqueConstraints = {
        @UniqueConstraint(name = "uk_asset_code", columnNames = "asset_code"),
        @UniqueConstraint(name = "uk_asset_hostname", columnNames = "hostname"),
        @UniqueConstraint(name = "uk_asset_management_ip", columnNames = "management_ip")
})
public class Asset {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "asset_code", nullable = false, updatable = false, length = 64)
    private String assetCode;

    @Column(nullable = false, length = 253)
    private String hostname;

    @Column(name = "management_ip", nullable = false, length = 45)
    private String managementIp;

    @Column(name = "ssh_port", nullable = false)
    private int sshPort;

    @Column(name = "os_type", nullable = false, length = 40)
    private String osType;

    @Column(name = "os_version", length = 80)
    private String osVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AssetEnvironment environment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AssetCriticality criticality;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AssetStatus status;

    @Column(name = "business_unit", nullable = false, length = 100)
    private String businessUnit;

    @Column(nullable = false, length = 100)
    private String owner;

    @Column(name = "data_center", nullable = false, length = 100)
    private String dataCenter;

    @Column(length = 100)
    private String zone;

    @Column(length = 500)
    private String description;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "cmdb_asset_tags", joinColumns = @JoinColumn(name = "asset_id"))
    @Column(name = "tag", nullable = false, length = 50)
    private Set<String> tags = new LinkedHashSet<>();

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Asset() {
    }

    public Asset(String assetCode, String hostname, String managementIp, int sshPort, String osType,
                 String osVersion, AssetEnvironment environment, AssetCriticality criticality,
                 AssetStatus status, String businessUnit, String owner, String dataCenter,
                 String zone, String description, Set<String> tags) {
        this.assetCode = assetCode;
        update(hostname, managementIp, sshPort, osType, osVersion, environment, criticality,
                businessUnit, owner, dataCenter, zone, description, tags);
        this.status = status;
    }

    public void update(String hostname, String managementIp, int sshPort, String osType,
                       String osVersion, AssetEnvironment environment, AssetCriticality criticality,
                       String businessUnit, String owner, String dataCenter, String zone, String description,
                       Set<String> tags) {
        this.hostname = hostname;
        this.managementIp = managementIp;
        this.sshPort = sshPort;
        this.osType = osType;
        this.osVersion = osVersion;
        this.environment = environment;
        this.criticality = criticality;
        this.businessUnit = businessUnit;
        this.owner = owner;
        this.dataCenter = dataCenter;
        this.zone = zone;
        this.description = description;
        this.tags.clear();
        this.tags.addAll(tags);
    }

    public void changeStatus(AssetStatus status) {
        this.status = status;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getAssetCode() { return assetCode; }
    public String getHostname() { return hostname; }
    public String getManagementIp() { return managementIp; }
    public int getSshPort() { return sshPort; }
    public String getOsType() { return osType; }
    public String getOsVersion() { return osVersion; }
    public AssetEnvironment getEnvironment() { return environment; }
    public AssetCriticality getCriticality() { return criticality; }
    public AssetStatus getStatus() { return status; }
    public String getBusinessUnit() { return businessUnit; }
    public String getOwner() { return owner; }
    public String getDataCenter() { return dataCenter; }
    public String getZone() { return zone; }
    public String getDescription() { return description; }
    public Set<String> getTags() { return Set.copyOf(tags); }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
