package com.company.ops.asset.controller;

import com.company.ops.asset.dto.AssetConnectionRequest;
import com.company.ops.asset.dto.AssetConnectionResponse;
import com.company.ops.asset.dto.AssetMonitorResponse;
import com.company.ops.asset.dto.SshHostKeyResponse;
import com.company.ops.asset.dto.SshConsoleCommandOption;
import com.company.ops.asset.dto.SshConsoleCommandRequest;
import com.company.ops.asset.dto.SshConsoleCommandResponse;
import com.company.ops.asset.dto.SshTerminalTicketResponse;
import com.company.ops.asset.service.AssetConnectionService;
import com.company.ops.asset.service.AssetMonitorService;
import com.company.ops.asset.service.AssetService;
import com.company.ops.asset.service.SshConsoleService;
import com.company.ops.asset.terminal.SshTerminalTicketService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/assets/{assetId}")
public class AssetConnectionController {
    private final AssetService assetService;
    private final AssetConnectionService connectionService;
    private final AssetMonitorService monitorService;
    private final SshConsoleService consoleService;
    private final SshTerminalTicketService terminalTicketService;

    public AssetConnectionController(AssetService assetService, AssetConnectionService connectionService,
                                     AssetMonitorService monitorService, SshConsoleService consoleService,
                                     SshTerminalTicketService terminalTicketService) {
        this.assetService = assetService;
        this.connectionService = connectionService;
        this.monitorService = monitorService;
        this.consoleService = consoleService;
        this.terminalTicketService = terminalTicketService;
    }

    @GetMapping("/connection")
    public AssetConnectionResponse getConnection(@PathVariable Long assetId, Authentication authentication) {
        assertAllowed(assetId, authentication);
        return connectionService.get(assetId);
    }

    @PutMapping("/connection")
    public AssetConnectionResponse saveConnection(@PathVariable Long assetId,
                                                  @Valid @RequestBody AssetConnectionRequest request,
                                                  Authentication authentication,
                                                  HttpServletRequest servletRequest) {
        assertAllowed(assetId, authentication);
        return connectionService.save(assetId, request, authentication.getName(), servletRequest.getRemoteAddr());
    }

    @DeleteMapping("/connection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteConnection(@PathVariable Long assetId, Authentication authentication,
                                 HttpServletRequest servletRequest) {
        assertAllowed(assetId, authentication);
        connectionService.delete(assetId, authentication.getName(), servletRequest.getRemoteAddr());
    }

    @PostMapping("/ssh-host-key/scan")
    public SshHostKeyResponse scanHostKey(@PathVariable Long assetId, Authentication authentication) {
        assertAllowed(assetId, authentication);
        return connectionService.scanHostKey(assetId);
    }

    @PostMapping("/connection/test")
    public AssetMonitorResponse testConnection(@PathVariable Long assetId, Authentication authentication,
                                               HttpServletRequest servletRequest) {
        assertAllowed(assetId, authentication);
        return monitorService.checkNow(assetId, authentication.getName(), servletRequest.getRemoteAddr());
    }

    @GetMapping("/monitor/history")
    public List<AssetMonitorResponse> monitorHistory(@PathVariable Long assetId,
                                                     @RequestParam(defaultValue = "50") int size,
                                                     Authentication authentication) {
        assertAllowed(assetId, authentication);
        return monitorService.history(assetId, size);
    }

    @GetMapping("/console/commands")
    public List<SshConsoleCommandOption> consoleCommands(@PathVariable Long assetId,
                                                          Authentication authentication) {
        assertAllowed(assetId, authentication);
        return consoleService.commands(assetId);
    }

    @PostMapping("/console/execute")
    public SshConsoleCommandResponse executeConsoleCommand(@PathVariable Long assetId,
                                                            @Valid @RequestBody SshConsoleCommandRequest request,
                                                            Authentication authentication,
                                                            HttpServletRequest servletRequest) {
        assertAllowed(assetId, authentication);
        return consoleService.execute(assetId, request.command(), authentication.getName(),
                servletRequest.getRemoteAddr());
    }

    @PostMapping("/terminal/tickets")
    public SshTerminalTicketResponse createTerminalTicket(@PathVariable Long assetId,
                                                           Authentication authentication,
                                                           HttpServletRequest servletRequest) {
        assertAllowed(assetId, authentication);
        boolean privileged = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("asset:all"));
        return terminalTicketService.issue(assetId, authentication.getName(), servletRequest.getRemoteAddr(), privileged);
    }

    private void assertAllowed(Long assetId, Authentication authentication) {
        boolean unrestricted = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("asset:all"));
        assetService.requireAllowed(assetId, authentication.getName(), unrestricted);
    }
}
