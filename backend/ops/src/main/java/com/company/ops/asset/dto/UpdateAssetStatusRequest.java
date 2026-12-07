package com.company.ops.asset.dto;

import com.company.ops.asset.entity.AssetStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record UpdateAssetStatusRequest(
        @NotNull AssetStatus status,
        @NotNull @PositiveOrZero Long version
) {
}
