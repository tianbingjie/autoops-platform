package com.company.ops.asset.controller;

import com.company.ops.asset.dto.TerminalSessionResponse;
import com.company.ops.asset.terminal.SshTerminalSessionService;
import com.company.ops.asset.terminal.SshTerminalWebSocketHandler;
import com.company.ops.asset.terminal.TerminalSessionStatus;
import com.company.ops.asset.terminal.TerminalRecordingService;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.dto.PageResponse;
import com.company.ops.common.exception.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping("/api/terminal-sessions")
public class TerminalSessionController {
    private final SshTerminalSessionService sessionService;
    private final SshTerminalWebSocketHandler terminalHandler;
    private final AuditService auditService;
    private final TerminalRecordingService recordingService;

    public TerminalSessionController(SshTerminalSessionService sessionService,
                                     SshTerminalWebSocketHandler terminalHandler,
                                     AuditService auditService, TerminalRecordingService recordingService) {
        this.sessionService = sessionService;
        this.terminalHandler = terminalHandler;
        this.auditService = auditService;
        this.recordingService = recordingService;
    }

    @GetMapping("/{id}/recording")
    public ResponseEntity<Resource> recording(@PathVariable String id) {
        var session = sessionService.require(id);
        if (session.getRecordingObjectKey() == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "该会话没有可用录像");
        }
        Resource resource = recordingService.load(session.getRecordingObjectKey());
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/x-ndjson"))
                .header("X-Recording-SHA256", session.getRecordingChecksum()).body(resource);
    }

    @GetMapping
    public PageResponse<TerminalSessionResponse> list(
            @RequestParam(required = false) TerminalSessionStatus status,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) Long assetId,
            Pageable pageable) {
        return sessionService.list(status, actor, assetId, pageable);
    }

    @PostMapping("/{id}/disconnect")
    public void disconnect(@PathVariable String id, Authentication authentication,
                           HttpServletRequest request) {
        if (!terminalHandler.forceDisconnect(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "终端会话不在线或已经结束");
        }
        auditService.record(authentication.getName(), request.getRemoteAddr(),
                "ASSET_SSH_TERMINAL_FORCE_DISCONNECT", "TERMINAL_SESSION", id, "SUCCESS", null);
    }
}
