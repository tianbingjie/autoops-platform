package com.company.ops.runner.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RunnerAuthRequest(@NotNull Long runnerId, @NotBlank String token) {
    @Override
    public String toString() {
        return "RunnerAuthRequest[runnerId=" + runnerId + ", token=***]";
    }
}
