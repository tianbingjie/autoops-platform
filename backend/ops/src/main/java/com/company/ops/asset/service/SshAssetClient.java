package com.company.ops.asset.service;

import com.company.ops.asset.dto.SshHostKeyResponse;
import com.company.ops.asset.entity.AssetAvailability;
import com.company.ops.asset.entity.SshAuthType;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import net.schmizz.sshj.SSHClient;
import net.schmizz.sshj.common.Buffer;
import net.schmizz.sshj.common.KeyType;
import net.schmizz.sshj.connection.channel.direct.Session;
import net.schmizz.sshj.sftp.FileAttributes;
import net.schmizz.sshj.sftp.FileMode;
import net.schmizz.sshj.sftp.OpenMode;
import net.schmizz.sshj.sftp.RemoteFile;
import net.schmizz.sshj.sftp.RenameFlags;
import net.schmizz.sshj.sftp.SFTPClient;
import net.schmizz.sshj.userauth.UserAuthException;
import net.schmizz.sshj.userauth.keyprovider.KeyProvider;
import net.schmizz.sshj.userauth.password.PasswordFinder;
import net.schmizz.sshj.userauth.password.Resource;
import net.schmizz.sshj.transport.verification.HostKeyVerifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SshAssetClient {
    private static final int MAX_OUTPUT_BYTES = 64 * 1024;
    private static final int MAX_CONSOLE_OUTPUT_BYTES = 128 * 1024;
    private static final String MONITOR_COMMAND = """
            LC_ALL=C
            printf 'uptime_seconds='; cut -d. -f1 /proc/uptime
            printf 'load_one='; cut -d' ' -f1 /proc/loadavg
            awk '/MemTotal:/ {t=$2} /MemAvailable:/ {a=$2} END {if(t>0) printf "memory_used_percent=%.2f\\n", (t-a)*100/t}' /proc/meminfo
            df -P / | awk 'NR==2 {gsub("%","",$5); print "disk_used_percent="$5}'
            """;

    private final int connectTimeoutMillis;
    private final int commandTimeoutMillis;
    private final int consoleTimeoutMillis;
    private final int fileTransferTimeoutMillis;

    public SshAssetClient(
            @Value("${app.asset-monitor.connect-timeout-millis:5000}") int connectTimeoutMillis,
            @Value("${app.asset-monitor.command-timeout-millis:8000}") int commandTimeoutMillis,
            @Value("${app.ssh-console.command-timeout-millis:15000}") int consoleTimeoutMillis,
            @Value("${app.sftp.timeout-millis:120000}") int fileTransferTimeoutMillis) {
        this.connectTimeoutMillis = connectTimeoutMillis;
        this.commandTimeoutMillis = commandTimeoutMillis;
        this.consoleTimeoutMillis = consoleTimeoutMillis;
        this.fileTransferTimeoutMillis = Math.max(10_000, fileTransferTimeoutMillis);
    }

    public SshHostKeyResponse scanHostKey(String host, int port) {
        AtomicReference<PublicKey> observedKey = new AtomicReference<>();
        try (SSHClient ssh = configuredClient()) {
            ssh.addHostKeyVerifier(new HostKeyVerifier() {
                @Override
                public boolean verify(String hostname, int remotePort, PublicKey key) {
                    observedKey.set(key);
                    return true;
                }

                @Override
                public List<String> findExistingAlgorithms(String hostname, int remotePort) {
                    return List.of();
                }
            });
            ssh.connect(host, port);
            PublicKey key = observedKey.get();
            if (key == null) {
                throw new IOException("SSH 服务未返回主机密钥");
            }
            return new SshHostKeyResponse(KeyType.fromKey(key).toString(), sha256Fingerprint(key),
                    Instant.now(), "探测结果尚未受信任，请在目标机侧核对指纹后再保存");
        } catch (IOException exception) {
            throw new SshConnectionException(safeMessage(exception), exception);
        }
    }

    public SshProbeResult probe(SshConnectionTarget target) {
        long started = System.nanoTime();
        try (SSHClient ssh = configuredClient()) {
            ssh.addHostKeyVerifier(target.hostKeyFingerprint());
            ssh.connect(target.host(), target.port());
            authenticate(ssh, target);

            Map<String, String> values;
            try (Session session = ssh.startSession()) {
                Session.Command command = session.exec(MONITOR_COMMAND);
                command.join(commandTimeoutMillis, TimeUnit.MILLISECONDS);
                if (command.getExitStatus() == null) {
                    throw new IOException("运行状态采集超时");
                }
                String stdout = new String(command.getInputStream().readNBytes(MAX_OUTPUT_BYTES), StandardCharsets.UTF_8);
                if (command.getExitStatus() != 0) {
                    throw new IOException("运行状态采集命令失败");
                }
                values = parse(stdout);
            }

            long latency = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            Double memory = decimal(values, "memory_used_percent");
            Double disk = decimal(values, "disk_used_percent");
            Double load = decimal(values, "load_one");
            Long uptime = whole(values, "uptime_seconds");
            AssetAvailability availability = isWarning(memory, disk)
                    ? AssetAvailability.WARNING : AssetAvailability.HEALTHY;
            String message = availability == AssetAvailability.WARNING
                    ? "SSH 正常，资源使用率达到告警阈值" : "SSH 与运行状态采集正常";
            return new SshProbeResult(availability, Instant.now(), latency, load, memory, disk, uptime, message);
        } catch (Exception exception) {
            return SshProbeResult.unreachable(safeMessage(exception));
        }
    }

    public SshCommandExecution executeCommand(SshConnectionTarget target, String commandText) {
        long started = System.nanoTime();
        try (SSHClient ssh = configuredClient()) {
            ssh.addHostKeyVerifier(target.hostKeyFingerprint());
            ssh.connect(target.host(), target.port());
            authenticate(ssh, target);

            try (Session session = ssh.startSession()) {
                Session.Command command = session.exec(commandText);
                command.join(consoleTimeoutMillis, TimeUnit.MILLISECONDS);
                if (command.getExitStatus() == null) {
                    command.close();
                    throw new IOException("SSH 控制台命令执行超时");
                }
                byte[] stdout = command.getInputStream().readNBytes(MAX_CONSOLE_OUTPUT_BYTES + 1);
                byte[] stderr = command.getErrorStream().readNBytes(MAX_CONSOLE_OUTPUT_BYTES + 1);
                boolean truncated = stdout.length > MAX_CONSOLE_OUTPUT_BYTES
                        || stderr.length > MAX_CONSOLE_OUTPUT_BYTES;
                String output = cleanConsoleOutput(stdout);
                String errorOutput = cleanConsoleOutput(stderr);
                return new SshCommandExecution(output, errorOutput, command.getExitStatus(),
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started), Instant.now(), truncated);
            }
        } catch (Exception exception) {
            throw new SshConnectionException(safeMessage(exception), exception);
        }
    }

    public InteractiveShell openInteractiveShell(SshConnectionTarget target, int columns, int rows) {
        SSHClient ssh = configuredInteractiveClient();
        Session session = null;
        try {
            ssh.addHostKeyVerifier(target.hostKeyFingerprint());
            ssh.connect(target.host(), target.port());
            ssh.getConnection().getKeepAlive().setKeepAliveInterval(30);
            authenticate(ssh, target);
            session = ssh.startSession();
            session.allocatePTY("xterm-256color", columns, rows, 0, 0, Map.of());
            Session.Shell shell = session.startShell();
            return new InteractiveShell(ssh, session, shell);
        } catch (Exception exception) {
            closeQuietly(session);
            closeQuietly(ssh);
            throw new SshConnectionException(safeMessage(exception), exception);
        }
    }

    public SftpUpload uploadFile(SshConnectionTarget target, String remoteDirectory, String filename,
                                 InputStream input, long expectedSize, boolean overwrite,
                                 long maxBytes, List<String> allowedRoots) {
        try (SSHClient ssh = configuredTransferClient()) {
            connectAndAuthenticate(ssh, target);
            try (SFTPClient sftp = ssh.newSFTPClient()) {
                String directory = sftp.canonicalize(remoteDirectory);
                assertAllowedPath(sftp, directory, allowedRoots);
                FileAttributes directoryAttributes = sftp.stat(directory);
                if (directoryAttributes.getType() != FileMode.Type.DIRECTORY) {
                    throw new SftpTransferException(SftpFailure.INVALID_TARGET, "上传目标必须是远程目录");
                }
                String targetPath = join(directory, filename);
                FileAttributes existing = sftp.statExistence(targetPath);
                if (existing != null) {
                    if (!overwrite) {
                        throw new SftpTransferException(SftpFailure.CONFLICT, "远程文件已存在，请确认覆盖后重试");
                    }
                    if (sftp.lstat(targetPath).getType() != FileMode.Type.REGULAR) {
                        throw new SftpTransferException(SftpFailure.INVALID_TARGET, "不能覆盖符号链接或非普通文件");
                    }
                    assertAllowedPath(sftp, sftp.canonicalize(targetPath), allowedRoots);
                }

                String temporaryPath = join(directory, ".autoops-upload-" + UUID.randomUUID() + ".tmp");
                MessageDigest digest = sha256();
                long transferred = 0;
                boolean temporaryCreated = false;
                try {
                    try (RemoteFile remote = sftp.open(temporaryPath,
                            EnumSet.of(OpenMode.WRITE, OpenMode.CREAT, OpenMode.EXCL), FileAttributes.EMPTY)) {
                        temporaryCreated = true;
                        byte[] buffer = new byte[32 * 1024];
                        int read;
                        while ((read = input.read(buffer)) >= 0) {
                            if (read == 0) continue;
                            transferred += read;
                            if (transferred > maxBytes || transferred > expectedSize) {
                                throw new SftpTransferException(SftpFailure.TOO_LARGE, "上传文件超过允许大小");
                            }
                            remote.write(transferred - read, buffer, 0, read);
                            digest.update(buffer, 0, read);
                        }
                    }
                    if (transferred != expectedSize) {
                        throw new SftpTransferException(SftpFailure.REMOTE_ERROR, "上传文件大小在传输过程中发生变化");
                    }
                    if (overwrite) {
                        sftp.rename(temporaryPath, targetPath, EnumSet.of(RenameFlags.OVERWRITE));
                    } else {
                        sftp.rename(temporaryPath, targetPath);
                    }
                    temporaryCreated = false;
                    return new SftpUpload(targetPath, transferred, HexFormat.of().formatHex(digest.digest()),
                            existing != null);
                } finally {
                    if (temporaryCreated) {
                        try { sftp.rm(temporaryPath); } catch (Exception ignored) { }
                    }
                }
            }
        } catch (SftpTransferException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new SftpTransferException(SftpFailure.REMOTE_ERROR, safeSftpMessage(exception), exception);
        }
    }

    public SftpFile describeFile(SshConnectionTarget target, String remotePath, long maxBytes,
                                 List<String> allowedRoots) {
        try (SSHClient ssh = configuredTransferClient()) {
            connectAndAuthenticate(ssh, target);
            try (SFTPClient sftp = ssh.newSFTPClient()) {
                String canonicalPath = sftp.canonicalize(remotePath);
                assertAllowedPath(sftp, canonicalPath, allowedRoots);
                FileAttributes attributes = sftp.stat(canonicalPath);
                if (attributes.getType() != FileMode.Type.REGULAR) {
                    throw new SftpTransferException(SftpFailure.INVALID_TARGET, "只允许下载普通文件");
                }
                if (attributes.getSize() > maxBytes) {
                    throw new SftpTransferException(SftpFailure.TOO_LARGE, "远程文件超过允许下载大小");
                }
                return new SftpFile(canonicalPath, filename(canonicalPath), attributes.getSize(),
                        Instant.ofEpochSecond(attributes.getMtime()));
            }
        } catch (SftpTransferException exception) {
            throw exception;
        } catch (net.schmizz.sshj.sftp.SFTPException exception) {
            throw new SftpTransferException(SftpFailure.NOT_FOUND, "远程文件不存在或不可读取", exception);
        } catch (Exception exception) {
            throw new SftpTransferException(SftpFailure.REMOTE_ERROR, safeSftpMessage(exception), exception);
        }
    }

    public SftpDownload downloadFile(SshConnectionTarget target, String remotePath, OutputStream output,
                                     long maxBytes, List<String> allowedRoots) {
        try (SSHClient ssh = configuredTransferClient()) {
            connectAndAuthenticate(ssh, target);
            try (SFTPClient sftp = ssh.newSFTPClient()) {
                String canonicalPath = sftp.canonicalize(remotePath);
                assertAllowedPath(sftp, canonicalPath, allowedRoots);
                FileAttributes attributes = sftp.stat(canonicalPath);
                if (attributes.getType() != FileMode.Type.REGULAR) {
                    throw new SftpTransferException(SftpFailure.INVALID_TARGET, "只允许下载普通文件");
                }
                if (attributes.getSize() > maxBytes) {
                    throw new SftpTransferException(SftpFailure.TOO_LARGE, "远程文件超过允许下载大小");
                }
                MessageDigest digest = sha256();
                long transferred = 0;
                try (RemoteFile remote = sftp.open(canonicalPath, EnumSet.of(OpenMode.READ))) {
                    byte[] buffer = new byte[32 * 1024];
                    while (true) {
                        int read = remote.read(transferred, buffer, 0, buffer.length);
                        if (read <= 0) break;
                        transferred += read;
                        if (transferred > maxBytes) {
                            throw new SftpTransferException(SftpFailure.TOO_LARGE, "远程文件超过允许下载大小");
                        }
                        output.write(buffer, 0, read);
                        digest.update(buffer, 0, read);
                    }
                }
                output.flush();
                return new SftpDownload(canonicalPath, transferred, HexFormat.of().formatHex(digest.digest()));
            }
        } catch (SftpTransferException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new SftpTransferException(SftpFailure.REMOTE_ERROR, safeSftpMessage(exception), exception);
        }
    }

    private SSHClient configuredClient() {
        SSHClient ssh = new SSHClient();
        ssh.setConnectTimeout(connectTimeoutMillis);
        ssh.setTimeout(Math.max(commandTimeoutMillis, consoleTimeoutMillis));
        return ssh;
    }

    private SSHClient configuredInteractiveClient() {
        SSHClient ssh = new SSHClient();
        ssh.setConnectTimeout(connectTimeoutMillis);
        ssh.setTimeout(0);
        return ssh;
    }

    private SSHClient configuredTransferClient() {
        SSHClient ssh = new SSHClient();
        ssh.setConnectTimeout(connectTimeoutMillis);
        ssh.setTimeout(fileTransferTimeoutMillis);
        return ssh;
    }

    private void connectAndAuthenticate(SSHClient ssh, SshConnectionTarget target) throws IOException {
        ssh.addHostKeyVerifier(target.hostKeyFingerprint());
        ssh.connect(target.host(), target.port());
        authenticate(ssh, target);
    }

    private void assertAllowedPath(SFTPClient sftp, String canonicalPath, List<String> allowedRoots)
            throws IOException {
        for (String configuredRoot : allowedRoots) {
            try {
                String canonicalRoot = sftp.canonicalize(configuredRoot);
                if (SftpPathPolicy.isWithin(canonicalPath, canonicalRoot)) return;
            } catch (IOException ignored) {
                // A configured root can be absent on some Linux distributions; evaluate the remaining roots.
            }
        }
        throw new SftpTransferException(SftpFailure.ACCESS_DENIED, "远程路径不在平台允许的文件传输目录内");
    }

    private MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception exception) {
            throw new IllegalStateException("当前 JVM 不支持 SHA-256", exception);
        }
    }

    private String join(String directory, String filename) {
        return (directory.endsWith("/") ? directory : directory + "/") + filename;
    }

    private String filename(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private String safeSftpMessage(Throwable exception) {
        String connectionMessage = safeMessage(exception);
        return connectionMessage.equals("SSH 连接失败") ? "SFTP 文件传输失败" : connectionMessage;
    }

    private void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) return;
        try {
            closeable.close();
        } catch (Exception ignored) {
            // Preserve the original connection error.
        }
    }

    private String cleanConsoleOutput(byte[] bytes) {
        byte[] limited = bytes.length > MAX_CONSOLE_OUTPUT_BYTES
                ? Arrays.copyOf(bytes, MAX_CONSOLE_OUTPUT_BYTES) : bytes;
        return new String(limited, StandardCharsets.UTF_8)
                .replaceAll("\\u001B\\[[;?0-9]*[ -/]*[@-~]", "")
                .replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "");
    }

    private void authenticate(SSHClient ssh, SshConnectionTarget target) throws IOException {
        if (target.authType() == SshAuthType.PASSWORD) {
            ssh.authPassword(target.username(), target.secret().toCharArray());
            return;
        }
        PasswordFinder passwordFinder = target.privateKeyPassphrase() == null ? null : new PasswordFinder() {
            @Override
            public char[] reqPassword(Resource<?> resource) {
                return target.privateKeyPassphrase().toCharArray();
            }

            @Override
            public boolean shouldRetry(Resource<?> resource) {
                return false;
            }
        };
        KeyProvider keyProvider = ssh.loadKeys(target.secret(), null, passwordFinder);
        ssh.authPublickey(target.username(), keyProvider);
    }

    private Map<String, String> parse(String output) {
        Map<String, String> values = new HashMap<>();
        output.lines().forEach(line -> {
            int separator = line.indexOf('=');
            if (separator > 0 && separator < line.length() - 1) {
                values.put(line.substring(0, separator).trim(), line.substring(separator + 1).trim());
            }
        });
        return values;
    }

    private Double decimal(Map<String, String> values, String key) {
        try {
            return values.containsKey(key) ? Double.valueOf(values.get(key)) : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private Long whole(Map<String, String> values, String key) {
        try {
            return values.containsKey(key) ? Long.valueOf(values.get(key)) : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private boolean isWarning(Double memory, Double disk) {
        return (memory != null && memory >= 90.0) || (disk != null && disk >= 90.0);
    }

    static String sha256Fingerprint(PublicKey key) {
        try {
            byte[] sshPublicKey = new Buffer.PlainBuffer().putPublicKey(key).getCompactData();
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(sshPublicKey);
            return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception exception) {
            throw new IllegalStateException("无法计算 SSH 主机指纹", exception);
        }
    }

    private String safeMessage(Throwable exception) {
        if (exception instanceof UserAuthException) {
            return "SSH 认证失败，请检查用户名和凭据";
        }
        String message = exception.getMessage() == null ? "" : exception.getMessage().toLowerCase();
        if (message.contains("fingerprint") || message.contains("host key") || message.contains("hostkey")) {
            return "SSH 主机指纹校验失败";
        }
        if (message.contains("timeout") || message.contains("timed out") || message.contains("超时")) {
            return "SSH 连接或状态采集超时";
        }
        if (message.contains("refused")) {
            return "SSH 端口拒绝连接";
        }
        return "SSH 连接失败";
    }

    public static final class SshConnectionException extends RuntimeException {
        public SshConnectionException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public enum SftpFailure { ACCESS_DENIED, NOT_FOUND, CONFLICT, TOO_LARGE, INVALID_TARGET, REMOTE_ERROR }

    public static final class SftpTransferException extends RuntimeException {
        private final SftpFailure failure;

        public SftpTransferException(SftpFailure failure, String message) {
            super(message);
            this.failure = failure;
        }

        public SftpTransferException(SftpFailure failure, String message, Throwable cause) {
            super(message, cause);
            this.failure = failure;
        }

        public SftpFailure failure() { return failure; }
    }

    public record SftpUpload(String remotePath, long sizeBytes, String sha256, boolean overwritten) { }
    public record SftpFile(String remotePath, String filename, long sizeBytes, Instant modifiedAt) { }
    public record SftpDownload(String remotePath, long sizeBytes, String sha256) { }

    public static final class InteractiveShell implements AutoCloseable {
        private final SSHClient ssh;
        private final Session session;
        private final Session.Shell shell;

        private InteractiveShell(SSHClient ssh, Session session, Session.Shell shell) {
            this.ssh = ssh;
            this.session = session;
            this.shell = shell;
        }

        public InputStream input() { return shell.getInputStream(); }
        public OutputStream output() { return shell.getOutputStream(); }

        public synchronized void resize(int columns, int rows) throws IOException {
            try {
                shell.changeWindowDimensions(columns, rows, 0, 0);
            } catch (Exception exception) {
                throw new IOException("调整 SSH 终端窗口失败", exception);
            }
        }

        public boolean isOpen() { return shell.isOpen(); }

        @Override
        public void close() {
            try { shell.close(); } catch (Exception ignored) { }
            try { session.close(); } catch (Exception ignored) { }
            try { ssh.disconnect(); } catch (Exception ignored) { }
            try { ssh.close(); } catch (Exception ignored) { }
        }
    }
}
