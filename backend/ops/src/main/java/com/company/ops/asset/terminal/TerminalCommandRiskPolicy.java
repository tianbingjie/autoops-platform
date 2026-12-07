package com.company.ops.asset.terminal;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TerminalCommandRiskPolicy {
    public enum Mode { OFF, ALERT, BLOCK }

    private static final List<Pattern> HIGH_RISK = List.of(
            Pattern.compile("(^|[;&|]\\s*)rm\\s+-[^\\n]*r[^\\n]*f", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|\\s)(mkfs(?:\\.[A-Za-z0-9]+)?|wipefs|fdisk|parted)(\\s|$)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|\\s)dd\\s+[^\\n]*of=/dev/", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|\\s)(shutdown|poweroff|reboot|halt)(\\s|$)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("iptables\\s+-F|nft\\s+flush", Pattern.CASE_INSENSITIVE),
            Pattern.compile("chmod\\s+-R\\s+777\\s+/", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|\\s)userdel\\s+", Pattern.CASE_INSENSITIVE),
            Pattern.compile("drop\\s+(database|table)", Pattern.CASE_INSENSITIVE));

    private final Mode mode;

    public TerminalCommandRiskPolicy(@Value("${app.web-ssh.high-risk-command-mode:BLOCK}") String mode) {
        Mode parsed;
        try { parsed = Mode.valueOf(mode.toUpperCase()); }
        catch (Exception exception) { parsed = Mode.BLOCK; }
        this.mode = parsed;
    }

    public Decision inspect(String command) {
        String normalized = command == null ? "" : command.trim().replaceAll("\\s+", " ");
        boolean risky = HIGH_RISK.stream().anyMatch(pattern -> pattern.matcher(normalized).find());
        return new Decision(risky, mode == Mode.BLOCK && risky, normalized);
    }

    public Mode mode() { return mode; }
    public record Decision(boolean highRisk, boolean blocked, String command) { }
}
