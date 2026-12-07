package com.company.ops.asset.importer.dto;

import java.time.Instant;
import java.util.List;

public record AssetImportPreviewResponse(String batchId, String filename, int totalRows,
                                         int validRows, int invalidRows, Instant expiresAt,
                                         List<AssetImportRowPreview> rows) {
}
