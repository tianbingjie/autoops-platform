package com.company.ops.asset.importer.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "asset_import_batches")
public class AssetImportBatch {
    @Id
    @Column(length = 36)
    private String id;
    @Column(name = "created_by", nullable = false, length = 50)
    private String createdBy;
    @Column(name = "source_filename", nullable = false, length = 255)
    private String sourceFilename;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AssetImportStatus status;
    @Column(name = "total_rows", nullable = false)
    private int totalRows;
    @Column(name = "valid_rows", nullable = false)
    private int validRows;
    @Column(name = "invalid_rows", nullable = false)
    private int invalidRows;
    @Lob
    @Column(name = "payload_json", nullable = false, columnDefinition = "longtext")
    private String payloadJson;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
    @Column(name = "committed_at")
    private Instant committedAt;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AssetImportBatch() {
    }

    public AssetImportBatch(String id, String createdBy, String sourceFilename, int totalRows,
                            int validRows, int invalidRows, String payloadJson, Instant expiresAt) {
        this.id = id;
        this.createdBy = createdBy;
        this.sourceFilename = sourceFilename;
        this.status = AssetImportStatus.PREVIEWED;
        this.totalRows = totalRows;
        this.validRows = validRows;
        this.invalidRows = invalidRows;
        this.payloadJson = payloadJson;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
    }

    public void commit() {
        status = AssetImportStatus.COMMITTED;
        committedAt = Instant.now();
    }

    public String getId() { return id; }
    public String getCreatedBy() { return createdBy; }
    public String getSourceFilename() { return sourceFilename; }
    public AssetImportStatus getStatus() { return status; }
    public int getTotalRows() { return totalRows; }
    public int getValidRows() { return validRows; }
    public int getInvalidRows() { return invalidRows; }
    public String getPayloadJson() { return payloadJson; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCommittedAt() { return committedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
