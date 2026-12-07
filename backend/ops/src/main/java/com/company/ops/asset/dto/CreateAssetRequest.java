package com.company.ops.asset.dto;

import com.company.ops.asset.entity.AssetCriticality;
import com.company.ops.asset.entity.AssetEnvironment;
import com.company.ops.asset.entity.AssetStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record CreateAssetRequest(
        @NotBlank @Size(max = 64)
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._-]*$", message = "格式不正确")
        String assetCode,
        @NotBlank @Size(max = 253) String hostname,
        @NotBlank @Size(max = 45)
        @Pattern(regexp = "^[0-9A-Fa-f:.]+$", message = "必须是 IP 地址")
        String managementIp,
        @Min(1) @Max(65535) int sshPort,
        @NotBlank @Size(max = 40) String osType,
        @Size(max = 80) String osVersion,
        @NotNull AssetEnvironment environment,
        @NotNull AssetCriticality criticality,
        @NotNull AssetStatus status,
        @NotBlank @Size(max = 100) String businessUnit,
        @NotBlank @Size(max = 100) String owner,
        @NotBlank @Size(max = 100) String dataCenter,
        @Size(max = 100) String zone,
        @Size(max = 500) String description,
        @Size(max = 20) Set<@Pattern(regexp = "^[A-Za-z0-9_.:-]{1,50}$", message = "标签格式不正确") String> tags
) {
}
