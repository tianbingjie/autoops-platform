package com.company.ops.monitoring;
import java.time.Instant;
public record MaintenanceWindowResponse(Long id,String name,MaintenanceScopeType scopeType,String scopeValue,Instant startsAt,Instant endsAt,
 String reason,String ticketNo,String createdBy,boolean enabled,boolean active,long version,Instant createdAt){public static MaintenanceWindowResponse from(MaintenanceWindow w){return new MaintenanceWindowResponse(w.getId(),w.getName(),w.getScopeType(),w.getScopeValue(),w.getStartsAt(),w.getEndsAt(),w.getReason(),w.getTicketNo(),w.getCreatedBy(),w.isEnabled(),w.activeAt(Instant.now()),w.getVersion(),w.getCreatedAt());}}
