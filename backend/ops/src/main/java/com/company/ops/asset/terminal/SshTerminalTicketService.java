package com.company.ops.asset.terminal;

import com.company.ops.asset.dto.SshTerminalTicketResponse;
import com.company.ops.asset.entity.Asset;
import com.company.ops.asset.entity.AssetStatus;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.asset.service.AssetConnectionService;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import com.company.ops.access.TemporaryAccessService;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class SshTerminalTicketService {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AssetRepository assetRepository;
    private final AssetConnectionService connectionService;
    private final AuditService auditService;
    private final TemporaryAccessService temporaryAccessService;
    private final int ticketTtlSeconds;
    private final int idleTimeoutSeconds;
    private final int maxSessionSeconds;
    private final int maxSessionsPerUser;
    private final int maxGlobalSessions;
    private final Map<String, TicketGrant> tickets = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> reservationsByUser = new ConcurrentHashMap<>();
    private final AtomicInteger globalReservations = new AtomicInteger();

    public SshTerminalTicketService(
            AssetRepository assetRepository,
            AssetConnectionService connectionService,
            AuditService auditService,
            TemporaryAccessService temporaryAccessService,
            @Value("${app.web-ssh.ticket-ttl-seconds:30}") int ticketTtlSeconds,
            @Value("${app.web-ssh.idle-timeout-seconds:1800}") int idleTimeoutSeconds,
            @Value("${app.web-ssh.max-session-seconds:14400}") int maxSessionSeconds,
            @Value("${app.web-ssh.max-concurrent-sessions-per-user:3}") int maxSessionsPerUser,
            @Value("${app.web-ssh.max-global-sessions:50}") int maxGlobalSessions) {
        this.assetRepository = assetRepository;
        this.connectionService = connectionService;
        this.auditService = auditService;
        this.temporaryAccessService = temporaryAccessService;
        this.ticketTtlSeconds = Math.max(10, ticketTtlSeconds);
        this.idleTimeoutSeconds = Math.max(60, idleTimeoutSeconds);
        this.maxSessionSeconds = Math.max(this.idleTimeoutSeconds, maxSessionSeconds);
        this.maxSessionsPerUser = Math.max(1, maxSessionsPerUser);
        this.maxGlobalSessions = Math.max(this.maxSessionsPerUser, maxGlobalSessions);
    }

    public SshTerminalTicketResponse issue(Long assetId, String actor, String sourceIp, boolean privileged) {
        cleanupExpired();
        Asset asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "资产不存在"));
        if (asset.getStatus() == AssetStatus.RETIRED) {
            throw new ApiException(HttpStatus.CONFLICT, "退役资产不能建立 SSH 终端会话");
        }
        temporaryAccessService.assertTerminalAllowed(asset, actor, privileged);
        connectionService.get(assetId);
        reserve(actor);
        Instant expiresAt = Instant.now().plusSeconds(ticketTtlSeconds);
        String value = randomTicket();
        TicketGrant grant = new TicketGrant(value, assetId, asset.getAssetCode(), asset.getHostname(),
                actor, sourceIp, expiresAt);
        tickets.put(value, grant);
        auditService.record(actor, sourceIp, "ASSET_SSH_TERMINAL_TICKET", "ASSET", assetId.toString(),
                "SUCCESS", "expiresAt=" + expiresAt);
        return new SshTerminalTicketResponse(value, "/ws/ssh-terminal?ticket=" + value,
                expiresAt, idleTimeoutSeconds, maxSessionSeconds);
    }

    public TicketGrant consume(String ticket) {
        cleanupExpired();
        TicketGrant grant = ticket == null ? null : tickets.remove(ticket);
        if (grant == null || !grant.expiresAt().isAfter(Instant.now())) {
            if (grant != null) release(grant);
            throw new IllegalArgumentException("SSH 终端连接票据无效或已过期");
        }
        return grant;
    }

    public void release(TicketGrant grant) {
        if (grant == null) return;
        AtomicInteger userCount = reservationsByUser.get(grant.actor());
        if (userCount != null && userCount.decrementAndGet() <= 0) {
            reservationsByUser.remove(grant.actor(), userCount);
        }
        globalReservations.updateAndGet(current -> Math.max(0, current - 1));
    }

    public int idleTimeoutSeconds() { return idleTimeoutSeconds; }
    public int maxSessionSeconds() { return maxSessionSeconds; }

    @Scheduled(fixedDelay = 15_000)
    public void cleanupExpired() {
        Instant now = Instant.now();
        tickets.forEach((value, grant) -> {
            if (!grant.expiresAt().isAfter(now) && tickets.remove(value, grant)) release(grant);
        });
    }

    private void reserve(String actor) {
        if (globalReservations.incrementAndGet() > maxGlobalSessions) {
            globalReservations.decrementAndGet();
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "平台 SSH 终端会话已达上限，请稍后重试");
        }
        AtomicInteger userCount = reservationsByUser.computeIfAbsent(actor, ignored -> new AtomicInteger());
        if (userCount.incrementAndGet() > maxSessionsPerUser) {
            userCount.decrementAndGet();
            globalReservations.decrementAndGet();
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "当前用户 SSH 终端会话已达上限 " + maxSessionsPerUser);
        }
    }

    private String randomTicket() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record TicketGrant(String ticket, Long assetId, String assetCode, String hostname,
                              String actor, String sourceIp, Instant expiresAt) { }
}
