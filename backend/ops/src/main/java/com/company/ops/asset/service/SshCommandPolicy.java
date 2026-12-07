package com.company.ops.asset.service;

import com.company.ops.asset.dto.SshConsoleCommandOption;
import com.company.ops.common.exception.ApiException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class SshCommandPolicy {
    private static final Pattern SERVICE_STATUS = Pattern.compile(
            "^systemctl status ([A-Za-z0-9_.@-]{1,80})$");
    private static final Pattern SERVICE_LOG = Pattern.compile(
            "^journalctl -u ([A-Za-z0-9_.@-]{1,80}) -n ([1-9][0-9]{0,2})$");
    private static final Map<String, String> EXACT_COMMANDS = exactCommands();
    private static final List<SshConsoleCommandOption> CATALOG = List.of(
            new SshConsoleCommandOption("hostname", "查看主机名"),
            new SshConsoleCommandOption("whoami", "查看当前 SSH 用户"),
            new SshConsoleCommandOption("uptime", "查看运行时间和负载"),
            new SshConsoleCommandOption("date", "查看服务器时间"),
            new SshConsoleCommandOption("uname -a", "查看内核信息"),
            new SshConsoleCommandOption("cat /etc/os-release", "查看操作系统版本"),
            new SshConsoleCommandOption("df -h", "查看文件系统使用率"),
            new SshConsoleCommandOption("free -m", "查看内存使用情况"),
            new SshConsoleCommandOption("lsblk", "查看块设备"),
            new SshConsoleCommandOption("ip -brief address", "查看网络地址"),
            new SshConsoleCommandOption("ip route", "查看路由"),
            new SshConsoleCommandOption("ss -lnt", "查看 TCP 监听端口"),
            new SshConsoleCommandOption("ps -eo pid,user,%cpu,%mem,stat,etime,comm --sort=-%cpu", "查看进程资源占用"),
            new SshConsoleCommandOption("systemctl --failed", "查看失败的 systemd 单元"),
            new SshConsoleCommandOption("systemctl status sshd", "查看指定服务状态，服务名可替换"),
            new SshConsoleCommandOption("journalctl -u sshd -n 50", "查看指定服务最近日志，行数 1～200")
    );

    public List<SshConsoleCommandOption> catalog() {
        return CATALOG;
    }

    public ResolvedCommand resolve(String input) {
        String normalized = input == null ? "" : input.trim().replaceAll("\\s+", " ");
        String exact = EXACT_COMMANDS.get(normalized);
        if (exact != null) {
            return new ResolvedCommand(normalized, exact);
        }

        Matcher status = SERVICE_STATUS.matcher(normalized);
        if (status.matches()) {
            String service = status.group(1);
            return new ResolvedCommand(normalized,
                    "LC_ALL=C SYSTEMD_COLORS=0 systemctl --no-pager --lines=60 status " + service);
        }

        Matcher log = SERVICE_LOG.matcher(normalized);
        if (log.matches()) {
            int lines = Integer.parseInt(log.group(2));
            if (lines <= 200) {
                String service = log.group(1);
                return new ResolvedCommand(normalized,
                        "LC_ALL=C SYSTEMD_COLORS=0 journalctl --no-pager -u " + service + " -n " + lines);
            }
        }

        throw new ApiException(HttpStatus.BAD_REQUEST,
                "命令不在 SSH 控制台白名单内；输入 help 查看允许的命令");
    }

    private static Map<String, String> exactCommands() {
        Map<String, String> commands = new LinkedHashMap<>();
        commands.put("hostname", "LC_ALL=C hostname");
        commands.put("whoami", "LC_ALL=C whoami");
        commands.put("uptime", "LC_ALL=C uptime");
        commands.put("date", "LC_ALL=C date");
        commands.put("uname -a", "LC_ALL=C uname -a");
        commands.put("cat /etc/os-release", "LC_ALL=C cat /etc/os-release");
        commands.put("df -h", "LC_ALL=C df -h");
        commands.put("free -m", "LC_ALL=C free -m");
        commands.put("lsblk", "LC_ALL=C lsblk");
        commands.put("ip -brief address", "LC_ALL=C ip -brief address");
        commands.put("ip route", "LC_ALL=C ip route");
        commands.put("ss -lnt", "LC_ALL=C ss -lnt");
        commands.put("ps -eo pid,user,%cpu,%mem,stat,etime,comm --sort=-%cpu",
                "LC_ALL=C ps -eo pid,user,%cpu,%mem,stat,etime,comm --sort=-%cpu");
        commands.put("systemctl --failed", "LC_ALL=C SYSTEMD_COLORS=0 systemctl --no-pager --failed");
        return Map.copyOf(commands);
    }

    public record ResolvedCommand(String displayCommand, String remoteCommand) {
    }
}
