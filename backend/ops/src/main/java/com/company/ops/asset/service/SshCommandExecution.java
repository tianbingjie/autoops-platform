package com.company.ops.asset.service;

import java.time.Instant;

record SshCommandExecution(String output, String errorOutput, int exitCode, long durationMs,
                           Instant executedAt, boolean truncated) {
}
