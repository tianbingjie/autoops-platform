package com.company.ops.asset.importer.dto;

import java.time.Instant;

public record AssetImportCommitResponse(String batchId, int createdCount, String status, Instant committedAt) {
}
