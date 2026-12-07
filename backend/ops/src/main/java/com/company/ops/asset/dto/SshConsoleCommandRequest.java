package com.company.ops.asset.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SshConsoleCommandRequest(
        @NotBlank @Size(max = 200) String command
) {
    @Override
    public String toString() {
        return "SshConsoleCommandRequest[command=***]";
    }
}
