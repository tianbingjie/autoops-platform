package com.company.ops.asset.controller;

import com.company.ops.asset.dto.SftpUploadResponse;
import com.company.ops.asset.service.AssetService;
import com.company.ops.asset.service.SftpFileTransferService;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/assets/{assetId}/files")
public class AssetFileTransferController {
    private final AssetService assetService;
    private final SftpFileTransferService transferService;

    public AssetFileTransferController(AssetService assetService, SftpFileTransferService transferService) {
        this.assetService = assetService;
        this.transferService = transferService;
    }

    @PostMapping(path = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SftpUploadResponse upload(@PathVariable Long assetId,
                                     @RequestParam String sessionId,
                                     @RequestParam String remoteDirectory,
                                     @RequestParam(defaultValue = "false") boolean overwrite,
                                     @RequestParam MultipartFile file,
                                     Authentication authentication,
                                     HttpServletRequest servletRequest) {
        boolean privileged = assertAllowed(assetId, authentication);
        return transferService.upload(assetId, sessionId, remoteDirectory, overwrite, file,
                authentication.getName(), servletRequest.getRemoteAddr(), privileged);
    }

    @GetMapping("/download")
    public ResponseEntity<StreamingResponseBody> download(@PathVariable Long assetId,
                                                           @RequestParam String sessionId,
                                                           @RequestParam String remotePath,
                                                           Authentication authentication,
                                                           HttpServletRequest servletRequest) {
        boolean privileged = assertAllowed(assetId, authentication);
        SftpFileTransferService.PreparedDownload prepared = transferService.prepareDownload(
                assetId, sessionId, remotePath, authentication.getName(), servletRequest.getRemoteAddr(), privileged);
        StreamingResponseBody body = output -> transferService.download(prepared, output);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(prepared.filename(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(prepared.sizeBytes())
                .lastModified(prepared.modifiedAt())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(body);
    }

    private boolean assertAllowed(Long assetId, Authentication authentication) {
        boolean unrestricted = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("asset:all"));
        assetService.requireAllowed(assetId, authentication.getName(), unrestricted);
        return unrestricted;
    }
}
