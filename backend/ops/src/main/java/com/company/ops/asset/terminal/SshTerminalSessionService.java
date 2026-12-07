package com.company.ops.asset.terminal;

import com.company.ops.asset.dto.TerminalSessionResponse;
import com.company.ops.common.dto.PageResponse;
import com.company.ops.common.exception.ApiException;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SshTerminalSessionService {
    private final SshTerminalSessionRepository repository;

    public SshTerminalSessionService(SshTerminalSessionRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void start(String id, SshTerminalTicketService.TicketGrant grant, Instant startedAt) {
        repository.save(new SshTerminalSession(id, grant.assetId(), grant.assetCode(), grant.hostname(),
                grant.actor(), grant.sourceIp(), startedAt));
    }

    @Transactional
    public void markOnline(String id, Instant connectedAt) {
        repository.findById(id).ifPresent(session -> session.markOnline(connectedAt));
    }

    @Transactional
    public void finish(String id, String reason, long bytesIn, long bytesOut, Instant endedAt) {
        repository.findById(id).ifPresent(session -> session.finish(reason, bytesIn, bytesOut, endedAt));
    }

    @Transactional
    public void attachRecording(String id, TerminalRecordingService.RecordingMetadata metadata) {
        repository.findById(id).ifPresent(session -> session.attachRecording(
                metadata.objectKey(), metadata.sha256(), metadata.sizeBytes()));
    }

    @Transactional(readOnly = true)
    public SshTerminalSession require(String id) {
        return repository.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "终端会话不存在"));
    }

    @Transactional(readOnly = true)
    public SshTerminalSession requireOwnedOnline(String id, Long assetId, String actor) {
        SshTerminalSession session = require(id);
        if (!session.getActor().equals(actor) || !session.getAssetId().equals(assetId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "终端会话不属于当前用户或资产");
        }
        if (session.getStatus() != TerminalSessionStatus.ONLINE) {
            throw new ApiException(HttpStatus.CONFLICT, "只有在线 SSH 终端会话可以传输文件");
        }
        return session;
    }

    @Transactional(readOnly = true)
    public PageResponse<TerminalSessionResponse> list(TerminalSessionStatus status, String actor,
                                                      Long assetId, Pageable pageable) {
        return PageResponse.from(repository.search(status, blankToNull(actor), assetId, pageable)
                .map(TerminalSessionResponse::from));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
