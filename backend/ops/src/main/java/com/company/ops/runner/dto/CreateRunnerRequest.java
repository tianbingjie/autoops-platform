package com.company.ops.runner.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateRunnerRequest(
        @NotBlank @Size(max = 80) @Pattern(regexp = "^[A-Za-z0-9_.-]+$") String name,
        @NotBlank @Size(max = 80) @Pattern(regexp = "^[A-Za-z0-9_.-]+$") String poolName
) {
}
