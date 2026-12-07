package com.company.ops.asset.dto;

import java.time.Instant;

public record SftpUploadResponse(String sessionId, String remotePath, String filename,
                                 long sizeBytes, String sha256, boolean overwritten, Instant uploadedAt) { }
