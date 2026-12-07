package com.company.ops.runner.dto;

import com.company.ops.task.entity.HostResultStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RunnerHostResultRequest(@NotBlank @Size(max = 64) String assetCode,
                                      @NotNull HostResultStatus status,
                                      boolean changed,
                                      @Size(max = 2000) String summary) {
}
