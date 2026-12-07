package com.company.ops.user.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record UpdateUserRolesRequest(
        @NotEmpty @Size(max = 5)
        Set<@Pattern(regexp = "^[A-Z_]{2,50}$") String> roles
) {
}
