package com.company.ops.monitoring;
import java.time.Instant;
public record AlertEventResponse(Long id,Long ruleId,String ruleName,Long assetId,String assetCode,String hostname,AlertStatus status,
 AlertSeverity severity,double observedValue,double thresholdValue,String summary,Instant pendingSince,Instant firedAt,Instant lastObservedAt,
 Instant resolvedAt,String acknowledgedBy,Instant acknowledgedAt,String acknowledgeComment,Instant silencedUntil,String silenceComment,long occurrenceCount,Long workOrderId,long version){
 public static AlertEventResponse from(AlertEvent e){return new AlertEventResponse(e.getId(),e.getRule().getId(),e.getRule().getName(),e.getAssetId(),e.getAssetCode(),e.getHostname(),e.getStatus(),e.getSeverity(),e.getObservedValue(),e.getThresholdValue(),e.getSummary(),e.getPendingSince(),e.getFiredAt(),e.getLastObservedAt(),e.getResolvedAt(),e.getAcknowledgedBy(),e.getAcknowledgedAt(),e.getAcknowledgeComment(),e.getSilencedUntil(),e.getSilenceComment(),e.getOccurrenceCount(),e.getWorkOrderId(),e.getVersion());}}
