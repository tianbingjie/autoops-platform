package com.company.ops.asset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.ops.common.exception.ApiException;
import org.junit.jupiter.api.Test;

class SshCommandPolicyTests {
    private final SshCommandPolicy policy = new SshCommandPolicy();

    @Test
    void resolvesExactAndBoundedParameterizedCommands() {
        assertThat(policy.resolve("  df   -h ").remoteCommand()).isEqualTo("LC_ALL=C df -h");
        assertThat(policy.resolve("systemctl status nginx.service").remoteCommand())
                .endsWith("status nginx.service");
        assertThat(policy.resolve("journalctl -u sshd -n 200").remoteCommand())
                .endsWith("-u sshd -n 200");
    }

    @Test
    void rejectsShellSyntaxAndCommandsOutsideAllowlist() {
        for (String command : new String[]{"id", "hostname; id", "df -h | cat", "cat /etc/shadow",
                "journalctl -u sshd -n 201", "systemctl restart nginx"}) {
            assertThatThrownBy(() -> policy.resolve(command))
                    .isInstanceOf(ApiException.class)
                    .hasMessageContaining("不在 SSH 控制台白名单");
        }
    }
}
