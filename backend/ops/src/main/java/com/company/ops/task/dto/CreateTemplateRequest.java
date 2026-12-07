package com.company.ops.task.dto;

import com.company.ops.task.entity.RiskLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record CreateTemplateRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 500) String description,
        @NotBlank @Size(max = 255) @Pattern(regexp = "^[A-Za-z0-9_./-]+\\.ya?ml$") String playbookPath,
        @NotBlank @Size(max = 64) @Pattern(regexp = "^[A-Za-z0-9._-]+$") String gitRevision,
        @NotNull RiskLevel riskLevel,
        boolean requiresApproval,
        @Size(max = 30) Set<@Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{0,49}$") String> allowedParameters
) {
}
