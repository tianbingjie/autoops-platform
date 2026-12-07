package com.company.ops.task.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record TemplateStatusRequest(boolean enabled, @NotNull @PositiveOrZero Long version) {
}
