package com.company.ops.asset.terminal;

import com.company.ops.asset.service.AssetConnectionService;
import com.company.ops.asset.service.SshAssetClient;
import com.company.ops.audit.service.AuditService;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class SshTerminalWebSocketHandler extends TextWebSocketHandler {
    private static final int INITIAL_COLUMNS = 120;
    private static final int INITIAL_ROWS = 32;
    private static final int MAX_INPUT_MESSAGE_BYTES = 64 * 1024;

    private final SshTerminalTicketService ticketService;
    private final AssetConnectionService connectionService;
    private final SshAssetClient sshAssetClient;
    private final AuditService auditService;
    private final SshTerminalSessionService sessionService;
    private final TerminalRecordingService recordingService;
    private final TerminalCommandRiskPolicy commandRiskPolicy;
    private final ObjectMapper objectMapper;
    private final Executor executor;
    private final Map<String, TerminalConnection> connections = new ConcurrentHashMap<>();
    private final Map<String, TerminalConnection> connectionsBySessionId = new ConcurrentHashMap<>();

    public SshTerminalWebSocketHandler(
            SshTerminalTicketService ticketService,
            AssetConnectionService connectionService,
            SshAssetClient sshAssetClient,
            AuditService auditService,
            SshTerminalSessionService sessionService,
            TerminalRecordingService recordingService,
            TerminalCommandRiskPolicy commandRiskPolicy,
            ObjectMapper objectMapper,
            @Qualifier("sshTerminalTaskExecutor") Executor executor) {
        this.ticketService = ticketService;
        this.connectionService = connectionService;
        this.sshAssetClient = sshAssetClient;
        this.auditService = auditService;
        this.sessionService = sessionService;
        this.recordingService = recordingService;
        this.commandRiskPolicy = commandRiskPolicy;
        this.objectMapper = objectMapper;
        this.executor = executor;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession rawSession) throws Exception {
        ConcurrentWebSocketSessionDecorator browser =
                new ConcurrentWebSocketSessionDecorator(rawSession, 10_000, 1024 * 1024);
        SshTerminalTicketService.TicketGrant grant;
        try {
            grant = ticketService.consume(ticketFrom(rawSession.getUri()));
        } catch (Exception exception) {
            sendJson(browser, Map.of("type", "error", "message", exception.getMessage()));
            browser.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        TerminalConnection connection = new TerminalConnection(UUID.randomUUID().toString(), browser, grant);
        connections.put(rawSession.getId(), connection);
        connectionsBySessionId.put(connection.id, connection);
        try {
            sessionService.start(connection.id, grant, connection.startedAt);
        } catch (Exception exception) {
            connections.remove(rawSession.getId(), connection);
            connectionsBySessionId.remove(connection.id, connection);
            ticketService.release(grant);
            sendJson(browser, Map.of("type", "error", "message", "无法创建 SSH 会话审计记录"));
            browser.close(CloseStatus.SERVER_ERROR);
            return;
        }
        try {
            connection.recorder = recordingService.open(connection.id, connection.startedAt);
        } catch (Exception exception) {
            auditService.record(grant.actor(), grant.sourceIp(), "ASSET_SSH_RECORDING_START", "ASSET",
                    grant.assetId().toString(), "FAILED", "sessionId=" + connection.id);
        }
        sendJson(browser, Map.of("type", "connecting", "sessionId", connection.id,
                "assetCode", grant.assetCode(), "hostname", grant.hostname()));
        try {
            executor.execute(() -> connectAndPump(connection));
        } catch (RejectedExecutionException exception) {
            sendError(connection, "SSH 终端服务繁忙，请稍后重试");
            close(connection, "SERVER_BUSY", CloseStatus.SERVICE_OVERLOAD);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        TerminalConnection connection = connections.get(session.getId());
        if (connection == null || connection.closed.get()) return;
        JsonNode payload = objectMapper.readTree(message.getPayload());
        String type = payload.path("type").asText("");
        switch (type) {
            case "input" -> handleInput(connection, payload.path("data").asText(""));
            case "resize" -> handleResize(connection, payload.path("cols").asInt(), payload.path("rows").asInt());
            case "ping" -> {
                connection.touch();
                sendJson(connection.browser, Map.of("type", "pong", "at", Instant.now().toString()));
            }
            case "close" -> close(connection, "CLIENT_CLOSED", CloseStatus.NORMAL);
            default -> sendError(connection, "不支持的终端消息类型");
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        TerminalConnection connection = connections.get(session.getId());
        if (connection != null) close(connection, "TRANSPORT_ERROR", CloseStatus.SERVER_ERROR);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        TerminalConnection connection = connections.get(session.getId());
        if (connection != null) close(connection, "BROWSER_DISCONNECTED", status);
    }

    @Scheduled(fixedDelay = 15_000)
    public void enforceTimeouts() {
        Instant now = Instant.now();
        connections.values().forEach(connection -> {
            if (Duration.between(connection.startedAt, now).toSeconds() >= ticketService.maxSessionSeconds()) {
                sendError(connection, "SSH 终端已达到最大会话时长");
                close(connection, "MAX_DURATION", CloseStatus.NORMAL);
            } else if (Duration.between(connection.lastActivity.get(), now).toSeconds()
                    >= ticketService.idleTimeoutSeconds()) {
                sendError(connection, "SSH 终端因长时间无操作已断开");
                close(connection, "IDLE_TIMEOUT", CloseStatus.NORMAL);
            }
        });
    }

    @PreDestroy
    public void shutdown() {
        connections.values().forEach(connection ->
                close(connection, "SERVER_SHUTDOWN", CloseStatus.GOING_AWAY));
    }

    public boolean forceDisconnect(String terminalSessionId) {
        TerminalConnection connection = connectionsBySessionId.get(terminalSessionId);
        if (connection == null || connection.closed.get()) return false;
        sendError(connection, "SSH 终端已被管理员强制断开");
        close(connection, "FORCED_BY_ADMIN", CloseStatus.POLICY_VIOLATION);
        return true;
    }

    private void connectAndPump(TerminalConnection connection) {
        try {
            SshAssetClient.InteractiveShell shell = sshAssetClient.openInteractiveShell(
                    connectionService.materialFor(connection.grant.assetId()), INITIAL_COLUMNS, INITIAL_ROWS);
            if (connection.closed.get()) {
                shell.close();
                return;
            }
            connection.shell = shell;
            connection.connectedAt = Instant.now();
            sessionService.markOnline(connection.id, connection.connectedAt);
            auditService.record(connection.grant.actor(), connection.grant.sourceIp(),
                    "ASSET_SSH_TERMINAL_START", "ASSET", connection.grant.assetId().toString(), "SUCCESS",
                    "sessionId=" + connection.id + ", assetCode=" + connection.grant.assetCode());
            sendJson(connection.browser, Map.of("type", "ready", "sessionId", connection.id,
                    "idleTimeoutSeconds", ticketService.idleTimeoutSeconds(),
                    "maxSessionSeconds", ticketService.maxSessionSeconds()));

            byte[] buffer = new byte[8192];
            int read;
            while (!connection.closed.get() && (read = shell.input().read(buffer)) >= 0) {
                if (read == 0) continue;
                connection.bytesOut.addAndGet(read);
                connection.touch();
                byte[] output = Arrays.copyOf(buffer, read);
                if (connection.recorder != null) connection.recorder.output(output);
                connection.browser.sendMessage(new BinaryMessage(output));
            }
            close(connection, "REMOTE_CLOSED", CloseStatus.NORMAL);
        } catch (SshAssetClient.SshConnectionException exception) {
            sendError(connection, exception.getMessage());
            close(connection, "SSH_CONNECT_FAILED", CloseStatus.SERVER_ERROR);
        } catch (Exception exception) {
            sendError(connection, "SSH 终端连接已中断");
            close(connection, "SSH_STREAM_ERROR", CloseStatus.SERVER_ERROR);
        }
    }

    private void handleInput(TerminalConnection connection, String data) throws IOException {
        data = inspectCommands(connection, data);
        byte[] bytes = data.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_INPUT_MESSAGE_BYTES) {
            sendError(connection, "单次终端输入过长");
            return;
        }
        SshAssetClient.InteractiveShell shell = connection.shell;
        if (shell == null || !shell.isOpen()) return;
        synchronized (connection.inputLock) {
            shell.output().write(bytes);
            shell.output().flush();
        }
        connection.bytesIn.addAndGet(bytes.length);
        connection.touch();
    }

    private String inspectCommands(TerminalConnection connection, String input) {
        if (commandRiskPolicy.mode() == TerminalCommandRiskPolicy.Mode.OFF || input.isEmpty()) return input;
        StringBuilder forwarded = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char character = input.charAt(i);
            if (character == '\r' || character == '\n') {
                TerminalCommandRiskPolicy.Decision decision = commandRiskPolicy.inspect(connection.commandBuffer.toString());
                connection.commandBuffer.setLength(0);
                if (decision.highRisk()) {
                    auditService.record(connection.grant.actor(), connection.grant.sourceIp(),
                            decision.blocked() ? "ASSET_SSH_HIGH_RISK_COMMAND_BLOCK" : "ASSET_SSH_HIGH_RISK_COMMAND_ALERT",
                            "ASSET", connection.grant.assetId().toString(),
                            decision.blocked() ? "BLOCKED" : "WARNING",
                            "sessionId=" + connection.id + ", command=" + sanitizeCommand(decision.command()));
                    if (decision.blocked()) {
                        forwarded.append('\u0003');
                        try { sendJson(connection.browser, Map.of("type", "warning",
                                "message", "高危命令已被策略阻断，请通过审批作业执行")); } catch (Exception ignored) { }
                        continue;
                    }
                }
                forwarded.append(character);
            } else if (character == '\b' || character == 127) {
                if (!connection.commandBuffer.isEmpty()) connection.commandBuffer.deleteCharAt(connection.commandBuffer.length() - 1);
                forwarded.append(character);
            } else if (character == 3) {
                connection.commandBuffer.setLength(0); forwarded.append(character);
            } else {
                if (connection.commandBuffer.length() < 4096 && !Character.isISOControl(character)) connection.commandBuffer.append(character);
                forwarded.append(character);
            }
        }
        return forwarded.toString();
    }

    private String sanitizeCommand(String command) {
        String safe = command.replaceAll("[\\r\\n]", " ");
        return safe.length() > 500 ? safe.substring(0, 500) : safe;
    }

    private void handleResize(TerminalConnection connection, int columns, int rows) throws IOException {
        if (columns < 20 || columns > 400 || rows < 5 || rows > 200) {
            sendError(connection, "终端窗口尺寸不合法");
            return;
        }
        SshAssetClient.InteractiveShell shell = connection.shell;
        if (shell != null && shell.isOpen()) shell.resize(columns, rows);
        connection.touch();
    }

    private void close(TerminalConnection connection, String reason, CloseStatus status) {
        if (!connection.closed.compareAndSet(false, true)) return;
        connections.remove(connection.browser.getId(), connection);
        connectionsBySessionId.remove(connection.id, connection);
        if (connection.shell != null) connection.shell.close();
        long durationSeconds = Math.max(0, Duration.between(connection.startedAt, Instant.now()).toSeconds());
        String result = connection.connectedAt == null ? "FAILED" : "SUCCESS";
        try {
            if (connection.recorder != null) {
                sessionService.attachRecording(connection.id, connection.recorder.finish());
            }
        } catch (Exception ignored) { }
        try {
            sessionService.finish(connection.id, reason, connection.bytesIn.get(), connection.bytesOut.get(), Instant.now());
            auditService.record(connection.grant.actor(), connection.grant.sourceIp(),
                    "ASSET_SSH_TERMINAL_END", "ASSET", connection.grant.assetId().toString(), result,
                    "sessionId=" + connection.id + ", reason=" + reason + ", durationSeconds=" + durationSeconds
                            + ", bytesIn=" + connection.bytesIn.get() + ", bytesOut=" + connection.bytesOut.get());
        } catch (Exception ignored) { }
        ticketService.release(connection.grant);
        try {
            if (connection.browser.isOpen()) {
                sendJson(connection.browser, Map.of("type", "closed", "reason", reason));
                connection.browser.close(status);
            }
        } catch (Exception ignored) { }
    }

    private void sendError(TerminalConnection connection, String message) {
        try {
            sendJson(connection.browser, Map.of("type", "error", "message", message));
        } catch (Exception ignored) { }
    }

    private void sendJson(WebSocketSession session, Map<String, ?> payload) throws IOException {
        if (session.isOpen()) session.sendMessage(new TextMessage(objectMapper.writeValueAsString(payload)));
    }

    private String ticketFrom(URI uri) {
        return uri == null ? null : UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst("ticket");
    }

    private static final class TerminalConnection {
        private final String id;
        private final ConcurrentWebSocketSessionDecorator browser;
        private final SshTerminalTicketService.TicketGrant grant;
        private final Instant startedAt = Instant.now();
        private final AtomicReference<Instant> lastActivity = new AtomicReference<>(startedAt);
        private final AtomicBoolean closed = new AtomicBoolean();
        private final AtomicLong bytesIn = new AtomicLong();
        private final AtomicLong bytesOut = new AtomicLong();
        private final Object inputLock = new Object();
        private volatile Instant connectedAt;
        private volatile SshAssetClient.InteractiveShell shell;
        private volatile TerminalRecordingService.Recorder recorder;
        private final StringBuilder commandBuffer = new StringBuilder();

        private TerminalConnection(String id, ConcurrentWebSocketSessionDecorator browser,
                                   SshTerminalTicketService.TicketGrant grant) {
            this.id = id;
            this.browser = browser;
            this.grant = grant;
        }

        private void touch() { lastActivity.set(Instant.now()); }
    }
}
