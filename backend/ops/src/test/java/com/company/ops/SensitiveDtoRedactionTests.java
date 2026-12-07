package com.company.ops;

import static org.assertj.core.api.Assertions.assertThat;

import com.company.ops.asset.dto.AssetConnectionRequest;
import com.company.ops.asset.entity.SshAuthType;
import com.company.ops.asset.dto.SshConsoleCommandRequest;
import com.company.ops.asset.dto.SshConsoleCommandResponse;
import com.company.ops.asset.dto.SshTerminalTicketResponse;
import com.company.ops.auth.dto.AuthResponse;
import com.company.ops.auth.dto.LoginRequest;
import com.company.ops.auth.dto.RegisterRequest;
import com.company.ops.runner.dto.RunnerAuthRequest;
import com.company.ops.runner.dto.RunnerCreatedResponse;
import com.company.ops.runner.dto.RunnerTaskResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SensitiveDtoRedactionTests {
    @Test
    void sensitiveDtoStringsNeverExposeCredentialsOrTokens() {
        String secret = "do-not-log-this-secret";
        List<Object> values = List.of(
                new LoginRequest("operator", secret),
                new RegisterRequest("operator", "operator@example.com", secret),
                new AuthResponse(secret, "Bearer", 3600, null),
                new AssetConnectionRequest(SshAuthType.PRIVATE_KEY, "autoops", secret, secret, secret,
                        "SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", true, 1L),
                new SshConsoleCommandRequest(secret),
                new SshConsoleCommandResponse("uptime", secret, secret, 0, 10, Instant.now(), false),
                new SshTerminalTicketResponse(secret, "/ws/ssh-terminal?ticket=" + secret,
                        Instant.now(), 1800, 14400),
                new RunnerAuthRequest(1L, secret),
                new RunnerCreatedResponse(1L, "runner", "prod", secret),
                new RunnerTaskResponse(1L, secret, Instant.now(), "check.yml", "v1",
                        Map.of("credential", secret), List.of())
        );

        values.forEach(value -> assertThat(value.toString()).doesNotContain(secret));
    }
}
