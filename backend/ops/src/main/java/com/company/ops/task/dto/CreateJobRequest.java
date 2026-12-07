package com.company.ops.task.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

public record CreateJobRequest(
        @NotBlank @Size(min = 8, max = 64) @Pattern(regexp = "^[A-Za-z0-9_-]+$") String requestKey,
        @NotNull Long templateId,
        @NotEmpty @Size(max = 200) List<@NotNull Long> assetIds,
        @NotBlank @Size(min = 5, max = 500) String reason,
        @Size(max = 100) String ticketNo,
        @Size(max = 30) Map<@Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{0,49}$") String,
                @Size(max = 500) String> parameters
) {
}
