package com.company.ops.monitoring;
import jakarta.validation.constraints.*;
import java.time.Instant;
public record CreateMaintenanceWindowRequest(@NotBlank @Size(max=120)String name,@NotNull MaintenanceScopeType scopeType,
 @Size(max=120)String scopeValue,@NotNull Instant startsAt,@NotNull Instant endsAt,@NotBlank @Size(max=500)String reason,@Size(max=100)String ticketNo){}
