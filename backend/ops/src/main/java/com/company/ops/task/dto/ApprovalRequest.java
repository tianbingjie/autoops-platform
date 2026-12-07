package com.company.ops.task.dto;

import jakarta.validation.constraints.Size;

public record ApprovalRequest(@Size(max = 500) String comment) {
}
