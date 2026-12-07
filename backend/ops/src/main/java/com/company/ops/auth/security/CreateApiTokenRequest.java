package com.company.ops.auth.security;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;

public record CreateApiTokenRequest(
        @NotBlank @Size(max = 80) String name,
        @NotEmpty @Size(max = 30) Set<@NotBlank @Size(max = 100) String> permissions,
        @Future Instant expiresAt
) { }
