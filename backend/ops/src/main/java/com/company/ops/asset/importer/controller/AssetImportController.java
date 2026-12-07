package com.company.ops.asset.importer.controller;

import com.company.ops.asset.importer.dto.AssetImportCommitResponse;
import com.company.ops.asset.importer.dto.AssetImportPreviewResponse;
import com.company.ops.asset.importer.service.AssetImportService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/assets/imports")
public class AssetImportController {
    private final AssetImportService assetImportService;

    public AssetImportController(AssetImportService assetImportService) {
        this.assetImportService = assetImportService;
    }

    @PostMapping("/preview")
    public AssetImportPreviewResponse preview(@RequestParam("file") MultipartFile file,
                                              Authentication authentication, HttpServletRequest request) {
        return assetImportService.preview(file, authentication.getName(), request.getRemoteAddr());
    }

    @PostMapping("/{batchId}/commit")
    public AssetImportCommitResponse commit(@PathVariable String batchId, Authentication authentication,
                                            HttpServletRequest request) {
        return assetImportService.commit(batchId, authentication.getName(), request.getRemoteAddr());
    }
}
