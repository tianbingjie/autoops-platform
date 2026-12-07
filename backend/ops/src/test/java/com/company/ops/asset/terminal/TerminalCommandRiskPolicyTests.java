package com.company.ops.asset.terminal;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

class TerminalCommandRiskPolicyTests {
    @Test
    void blocksDestructiveCommandsInBlockMode() {
        TerminalCommandRiskPolicy policy = new TerminalCommandRiskPolicy("BLOCK");
        assertThat(policy.inspect("rm -rf /var/lib/app").highRisk()).isTrue();
        assertThat(policy.inspect("rm -rf /var/lib/app").blocked()).isTrue();
        assertThat(policy.inspect("dd if=/dev/zero of=/dev/sda").blocked()).isTrue();
        assertThat(policy.inspect("reboot").blocked()).isTrue();
    }

    @Test
    void allowsNormalCommandsAndAlertModeDoesNotBlock() {
        assertThat(new TerminalCommandRiskPolicy("BLOCK").inspect("tail -f /var/log/messages").highRisk()).isFalse();
        var decision = new TerminalCommandRiskPolicy("ALERT").inspect("mkfs.ext4 /dev/vdb");
        assertThat(decision.highRisk()).isTrue();
        assertThat(decision.blocked()).isFalse();
    }
}
