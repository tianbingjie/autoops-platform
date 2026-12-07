package com.company.ops.monitoring;
import com.company.ops.asset.entity.AssetEnvironment;
import java.time.Instant;
public record AlertRuleResponse(Long id,String name,AlertMetric metric,AlertOperator operator,double threshold,long durationSeconds,
 AlertSeverity severity,AssetEnvironment environment,String businessUnit,boolean enabled,boolean webhookEnabled,long version,Instant createdAt,Instant updatedAt){
 public static AlertRuleResponse from(AlertRule r){return new AlertRuleResponse(r.getId(),r.getName(),r.getMetric(),r.getOperator(),r.getThreshold(),r.getDurationSeconds(),r.getSeverity(),r.getEnvironment(),r.getBusinessUnit(),r.isEnabled(),r.isWebhookEnabled(),r.getVersion(),r.getCreatedAt(),r.getUpdatedAt());}}
