package com.company.ops.monitoring;

import com.company.ops.asset.entity.*;
import com.company.ops.notification.NotificationService;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AlertEvaluationService {
    private static final EnumSet<AlertStatus> ACTIVE=EnumSet.of(AlertStatus.PENDING,AlertStatus.FIRING,AlertStatus.ACKNOWLEDGED);
    private final AlertRuleRepository rules;private final AlertEventRepository events;private final MaintenanceWindowService maintenance;private final NotificationService notifications;
    public AlertEvaluationService(AlertRuleRepository rules,AlertEventRepository events,MaintenanceWindowService maintenance,NotificationService notifications){this.rules=rules;this.events=events;this.maintenance=maintenance;this.notifications=notifications;}
    @Transactional public void evaluate(Asset asset,SshProbeResultView snapshot){Instant at=snapshot.checkedAt();if(maintenance.isActiveFor(asset,at)){resolveAll(asset,at);return;}for(AlertRule rule:rules.findByEnabledTrue()){if(!applies(rule,asset))continue;Double observed=value(rule.getMetric(),snapshot);Optional<AlertEvent> current=events.findFirstByRuleIdAndAssetIdAndStatusInOrderByPendingSinceDesc(rule.getId(),asset.getId(),ACTIVE);boolean violated=observed!=null&&rule.getOperator().matches(observed,rule.getThreshold());if(violated){String summary=rule.getName()+": "+asset.getHostname()+" 当前值 "+format(observed)+"，阈值 "+format(rule.getThreshold());if(current.isEmpty()){AlertEvent created=events.save(new AlertEvent(rule,asset.getId(),asset.getAssetCode(),asset.getHostname(),observed,summary,at));if(created.getStatus()==AlertStatus.FIRING)notify(created);}else{AlertEvent event=current.get();boolean firedNow=event.observe(observed,summary,at);if(firedNow)notify(event);}}else current.ifPresent(event->{event.resolve(at);if(event.getFiredAt()!=null)notifications.sendAlert("ALERT_RESOLVED",event.getId(),event.getSeverity().name(),event.getSummary());});}}
    private void resolveAll(Asset asset,Instant at){for(AlertRule rule:rules.findByEnabledTrue())events.findFirstByRuleIdAndAssetIdAndStatusInOrderByPendingSinceDesc(rule.getId(),asset.getId(),ACTIVE).ifPresent(e->e.resolve(at));}
    private boolean applies(AlertRule r,Asset a){return(r.getEnvironment()==null||r.getEnvironment()==a.getEnvironment())&&(r.getBusinessUnit()==null||r.getBusinessUnit().equals(a.getBusinessUnit()));}
    private Double value(AlertMetric m,SshProbeResultView s){return switch(m){case AVAILABILITY->s.availability()==AssetAvailability.HEALTHY?1d:s.availability()==AssetAvailability.WARNING?.5d:0d;case LATENCY_MS->s.latencyMs()==null?null:s.latencyMs().doubleValue();case LOAD_ONE->s.loadOne();case MEMORY_USED_PERCENT->s.memoryUsedPercent();case DISK_USED_PERCENT->s.diskUsedPercent();};}
    private void notify(AlertEvent e){if(e.getRule().isWebhookEnabled()&&!e.isNotificationSilenced(Instant.now()))notifications.sendAlert("ALERT_FIRING",e.getId(),e.getSeverity().name(),e.getSummary());}
    private String format(double v){return String.format(java.util.Locale.ROOT,"%.2f",v);}
    public record SshProbeResultView(AssetAvailability availability,Instant checkedAt,Long latencyMs,Double loadOne,Double memoryUsedPercent,Double diskUsedPercent){}
}
