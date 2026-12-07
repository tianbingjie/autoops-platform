package com.company.ops.asset.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "cmdb_asset_credentials",
        uniqueConstraints = @UniqueConstraint(name = "uk_asset_credential_asset", columnNames = "asset_id"))
public class AssetCredential {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Enumerated(EnumType.STRING)
    @Column(name = "auth_type", nullable = false, length = 20)
    private SshAuthType authType;

    @Column(name = "ssh_username", nullable = false, length = 64)
    private String username;

    @Column(name = "encrypted_secret", nullable = false, length = 49152)
    private String encryptedSecret;

    @Column(name = "encrypted_passphrase", length = 2048)
    private String encryptedPassphrase;

    @Column(name = "host_key_fingerprint", nullable = false, length = 100)
    private String hostKeyFingerprint;

    @Column(name = "monitoring_enabled", nullable = false)
    private boolean monitoringEnabled;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssetCredential() {
    }

    public AssetCredential(Asset asset, SshAuthType authType, String username, String encryptedSecret,
                           String encryptedPassphrase, String hostKeyFingerprint, boolean monitoringEnabled) {
        this.asset = asset;
        update(authType, username, encryptedSecret, encryptedPassphrase, hostKeyFingerprint, monitoringEnabled);
    }

    public void update(SshAuthType authType, String username, String encryptedSecret,
                       String encryptedPassphrase, String hostKeyFingerprint, boolean monitoringEnabled) {
        this.authType = authType;
        this.username = username;
        this.encryptedSecret = encryptedSecret;
        this.encryptedPassphrase = encryptedPassphrase;
        this.hostKeyFingerprint = hostKeyFingerprint;
        this.monitoringEnabled = monitoringEnabled;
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
    public Long getAssetId() { return asset.getId(); }
    public SshAuthType getAuthType() { return authType; }
    public String getUsername() { return username; }
    public String getEncryptedSecret() { return encryptedSecret; }
    public String getEncryptedPassphrase() { return encryptedPassphrase; }
    public String getHostKeyFingerprint() { return hostKeyFingerprint; }
    public boolean isMonitoringEnabled() { return monitoringEnabled; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
