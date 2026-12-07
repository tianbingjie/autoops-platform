package com.company.ops.monitoring;
import com.company.ops.asset.entity.AssetEnvironment;
import jakarta.validation.constraints.*;
public record CreateAlertRuleRequest(@NotBlank @Size(max=120)String name,@NotNull AlertMetric metric,@NotNull AlertOperator operator,
 @NotNull @DecimalMin("0.0")Double threshold,@Min(0) @Max(86400)long durationSeconds,@NotNull AlertSeverity severity,
 AssetEnvironment environment,@Size(max=100)String businessUnit,boolean enabled,boolean webhookEnabled){}
