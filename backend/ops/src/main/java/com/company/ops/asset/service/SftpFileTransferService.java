package com.company.ops.asset.service;

import com.company.ops.access.TemporaryAccessService;
import com.company.ops.asset.dto.SftpUploadResponse;
import com.company.ops.asset.entity.Asset;
import com.company.ops.asset.entity.AssetStatus;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.asset.terminal.SshTerminalSessionService;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Semaphore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class SftpFileTransferService {
    private final AssetRepository assetRepository;
    private final AssetConnectionService connectionService;
    private final SshTerminalSessionService terminalSessionService;
    private final TemporaryAccessService temporaryAccessService;
    private final SshAssetClient sshAssetClient;
    private final AuditService auditService;
    private final boolean enabled;
    private final boolean uploadEnabled;
    private final long maxUploadBytes;
    private final long maxDownloadBytes;
    private final List<String> uploadRoots;
    private final List<String> downloadRoots;
    private final Semaphore transferSlots;

    public SftpFileTransferService(
            AssetRepository assetRepository,
            AssetConnectionService connectionService,
            SshTerminalSessionService terminalSessionService,
            TemporaryAccessService temporaryAccessService,
            SshAssetClient sshAssetClient,
            AuditService auditService,
            @Value("${app.sftp.enabled:true}") boolean enabled,
            @Value("${app.sftp.upload-enabled:true}") boolean uploadEnabled,
            @Value("${app.sftp.max-upload-bytes:52428800}") long maxUploadBytes,
            @Value("${app.sftp.max-download-bytes:104857600}") long maxDownloadBytes,
            @Value("${app.sftp.upload-allowed-roots:/tmp,/home}") String uploadRoots,
            @Value("${app.sftp.download-allowed-roots:/tmp,/home,/var/log}") String downloadRoots,
            @Value("${app.sftp.max-concurrent-transfers:10}") int maxConcurrentTransfers) {
        this.assetRepository = assetRepository;
        this.connectionService = connectionService;
        this.terminalSessionService = terminalSessionService;
        this.temporaryAccessService = temporaryAccessService;
        this.sshAssetClient = sshAssetClient;
        this.auditService = auditService;
        this.enabled = enabled;
        this.uploadEnabled = uploadEnabled;
        this.maxUploadBytes = Math.max(1, maxUploadBytes);
        this.maxDownloadBytes = Math.max(1, maxDownloadBytes);
        this.uploadRoots = SftpPathPolicy.parseRoots(uploadRoots);
        this.downloadRoots = SftpPathPolicy.parseRoots(downloadRoots);
        this.transferSlots = new Semaphore(Math.max(1, maxConcurrentTransfers), true);
    }

    public SftpUploadResponse upload(Long assetId, String sessionId, String remoteDirectory,
                                     boolean overwrite, MultipartFile file, String actor,
                                     String sourceIp, boolean privileged) {
        requireEnabled(true);
        TransferContext context = requireContext(assetId, sessionId, actor, privileged);
        String directory = SftpPathPolicy.requireAbsolute(remoteDirectory, "远程目录");
        String filename = SftpPathPolicy.safeFilename(file == null ? null : file.getOriginalFilename());
        long size = file == null ? 0 : file.getSize();
        if (size > maxUploadBytes) {
            audit(context, sourceIp, "ASSET_SFTP_UPLOAD", "FAILED",
                    "path=" + directory + "/" + filename + ", reason=file-too-large");
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "上传文件不能超过 " + humanSize(maxUploadBytes));
        }
        try (InputStream input = file.getInputStream()) {
            SshAssetClient.SftpUpload result = withSlot(() -> sshAssetClient.uploadFile(
                    context.target, directory, filename, input, size, overwrite, maxUploadBytes, uploadRoots));
            Instant uploadedAt = Instant.now();
            audit(context, sourceIp, "ASSET_SFTP_UPLOAD", "SUCCESS",
                    "session=" + sessionId + ", path=" + result.remotePath() + ", bytes=" + result.sizeBytes()
                            + ", sha256=" + result.sha256() + ", overwrite=" + overwrite);
            return new SftpUploadResponse(sessionId, result.remotePath(), filename, result.sizeBytes(),
                    result.sha256(), result.overwritten(), uploadedAt);
        } catch (ApiException exception) {
            throw exception;
        } catch (SshAssetClient.SftpTransferException exception) {
            audit(context, sourceIp, "ASSET_SFTP_UPLOAD", "FAILED",
                    "session=" + sessionId + ", path=" + directory + "/" + filename
                            + ", reason=" + exception.failure());
            throw map(exception);
        } catch (Exception exception) {
            audit(context, sourceIp, "ASSET_SFTP_UPLOAD", "FAILED",
                    "session=" + sessionId + ", path=" + directory + "/" + filename + ", reason=stream-error");
            throw new ApiException(HttpStatus.BAD_GATEWAY, "读取上传文件或 SFTP 传输失败");
        }
    }

    public PreparedDownload prepareDownload(Long assetId, String sessionId, String remotePath,
                                            String actor, String sourceIp, boolean privileged) {
        requireEnabled(false);
        TransferContext context = requireContext(assetId, sessionId, actor, privileged);
        String path = SftpPathPolicy.requireAbsolute(remotePath, "远程文件路径");
        try {
            SshAssetClient.SftpFile file = withSlot(() -> sshAssetClient.describeFile(
                    context.target, path, maxDownloadBytes, downloadRoots));
            return new PreparedDownload(context, sessionId, sourceIp, file);
        } catch (SshAssetClient.SftpTransferException exception) {
            audit(context, sourceIp, "ASSET_SFTP_DOWNLOAD", "FAILED",
                    "session=" + sessionId + ", path=" + path + ", reason=" + exception.failure());
            throw map(exception);
        }
    }

    public void download(PreparedDownload prepared, OutputStream output) {
        TransferContext context = prepared.context;
        try {
            SshAssetClient.SftpDownload result = withSlot(() -> sshAssetClient.downloadFile(
                    context.target, prepared.file.remotePath(), output, maxDownloadBytes, downloadRoots));
            audit(context, prepared.sourceIp, "ASSET_SFTP_DOWNLOAD", "SUCCESS",
                    "session=" + prepared.sessionId + ", path=" + result.remotePath() + ", bytes="
                            + result.sizeBytes() + ", sha256=" + result.sha256());
        } catch (SshAssetClient.SftpTransferException exception) {
            audit(context, prepared.sourceIp, "ASSET_SFTP_DOWNLOAD", "FAILED",
                    "session=" + prepared.sessionId + ", path=" + prepared.file.remotePath()
                            + ", reason=" + exception.failure());
            throw map(exception);
        }
    }

    private TransferContext requireContext(Long assetId, String sessionId, String actor, boolean privileged) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "终端会话 ID 不能为空");
        }
        terminalSessionService.requireOwnedOnline(sessionId.trim(), assetId, actor);
        Asset asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "资产不存在"));
        if (asset.getStatus() == AssetStatus.RETIRED) {
            throw new ApiException(HttpStatus.CONFLICT, "退役资产不能传输文件");
        }
        temporaryAccessService.assertTerminalAllowed(asset, actor, privileged);
        return new TransferContext(assetId, actor, connectionService.materialFor(assetId));
    }

    private void requireEnabled(boolean upload) {
        if (!enabled || (upload && !uploadEnabled)) {
            throw new ApiException(HttpStatus.FORBIDDEN, upload ? "平台已关闭 SFTP 文件上传" : "平台已关闭 SFTP 文件下载");
        }
    }

    private <T> T withSlot(TransferOperation<T> operation) {
        if (!transferSlots.tryAcquire()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "文件传输并发已达上限，请稍后重试");
        }
        try {
            return operation.run();
        } finally {
            transferSlots.release();
        }
    }

    private ApiException map(SshAssetClient.SftpTransferException exception) {
        HttpStatus status = switch (exception.failure()) {
            case ACCESS_DENIED -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
            case INVALID_TARGET -> HttpStatus.BAD_REQUEST;
            case REMOTE_ERROR -> HttpStatus.BAD_GATEWAY;
        };
        return new ApiException(status, exception.getMessage());
    }

    private void audit(TransferContext context, String sourceIp, String action, String result, String details) {
        auditService.record(context.actor, sourceIp, action, "ASSET", context.assetId.toString(), result, details);
    }

    private String humanSize(long bytes) {
        if (bytes >= 1024 * 1024) return (bytes / (1024 * 1024)) + " MB";
        if (bytes >= 1024) return (bytes / 1024) + " KB";
        return bytes + " B";
    }

    @FunctionalInterface
    private interface TransferOperation<T> { T run(); }

    private record TransferContext(Long assetId, String actor, SshConnectionTarget target) { }

    public static final class PreparedDownload {
        private final TransferContext context;
        private final String sessionId;
        private final String sourceIp;
        private final SshAssetClient.SftpFile file;

        private PreparedDownload(TransferContext context, String sessionId, String sourceIp,
                                 SshAssetClient.SftpFile file) {
            this.context = context;
            this.sessionId = sessionId;
            this.sourceIp = sourceIp;
            this.file = file;
        }

        public String remotePath() { return file.remotePath(); }
        public String filename() { return file.filename(); }
        public long sizeBytes() { return file.sizeBytes(); }
        public Instant modifiedAt() { return file.modifiedAt(); }
    }
}
