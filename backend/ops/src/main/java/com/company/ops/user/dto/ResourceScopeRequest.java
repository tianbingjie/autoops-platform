package com.company.ops.user.dto;

import com.company.ops.user.entity.ScopeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record ResourceScopeRequest(@NotNull @Size(max=50) Set<@Valid Item> scopes) {
    public record Item(@NotNull ScopeType type,
                       @NotNull @Pattern(regexp="^[A-Za-z0-9_.:-]{1,100}$") String value) {}
}
