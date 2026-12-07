package com.company.ops.monitoring;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;

@Entity
@Table(name="alert_events")
public class AlertEvent {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.EAGER,optional=false) @JoinColumn(name="rule_id",nullable=false) private AlertRule rule;
    @Column(name="asset_id",nullable=false) private Long assetId;
    @Column(name="asset_code",nullable=false,length=64) private String assetCode;
    @Column(nullable=false,length=253) private String hostname;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private AlertStatus status;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private AlertSeverity severity;
    @Column(name="observed_value",nullable=false) private double observedValue;
    @Column(name="threshold_value",nullable=false) private double thresholdValue;
    @Column(nullable=false,length=500) private String summary;
    @Column(name="pending_since",nullable=false) private Instant pendingSince;
    @Column(name="fired_at") private Instant firedAt;
    @Column(name="last_observed_at",nullable=false) private Instant lastObservedAt;
    @Column(name="resolved_at") private Instant resolvedAt;
    @Column(name="acknowledged_by",length=50) private String acknowledgedBy;
    @Column(name="acknowledged_at") private Instant acknowledgedAt;
    @Column(name="acknowledge_comment",length=500) private String acknowledgeComment;
    @Column(name="silenced_until") private Instant silencedUntil;
    @Column(name="silence_comment",length=500) private String silenceComment;
    @Column(name="occurrence_count",nullable=false) private long occurrenceCount;
    @Column(name="work_order_id") private Long workOrderId;
    @Version @Column(nullable=false) private long version;
    protected AlertEvent(){}
    public AlertEvent(AlertRule rule,Long assetId,String assetCode,String hostname,double value,String summary,Instant at){this.rule=rule;this.assetId=assetId;this.assetCode=assetCode;this.hostname=hostname;this.status=AlertStatus.PENDING;this.severity=rule.getSeverity();this.observedValue=value;this.thresholdValue=rule.getThreshold();this.summary=summary;this.pendingSince=at;this.lastObservedAt=at;this.occurrenceCount=1;promoteIfDue(at);}
    public boolean observe(double value,String text,Instant at){observedValue=value;summary=text;lastObservedAt=at;occurrenceCount++;return promoteIfDue(at);}
    private boolean promoteIfDue(Instant at){if(status==AlertStatus.PENDING&&Duration.between(pendingSince,at).toSeconds()>=rule.getDurationSeconds()){status=AlertStatus.FIRING;firedAt=at;return true;}return false;}
    public void acknowledge(String actor,String comment,Instant at){if(status==AlertStatus.FIRING){status=AlertStatus.ACKNOWLEDGED;acknowledgedBy=actor;acknowledgedAt=at;acknowledgeComment=comment;}}
    public void silence(Instant until,String comment){silencedUntil=until;silenceComment=comment;}
    public void resolve(Instant at){status=AlertStatus.RESOLVED;resolvedAt=at;}
    public void linkWorkOrder(Long id){workOrderId=id;}
    public boolean isActive(){return status!=AlertStatus.RESOLVED;} public boolean isNotificationSilenced(Instant at){return silencedUntil!=null&&silencedUntil.isAfter(at);}
    public Long getId(){return id;} public AlertRule getRule(){return rule;} public Long getAssetId(){return assetId;} public String getAssetCode(){return assetCode;} public String getHostname(){return hostname;}
    public AlertStatus getStatus(){return status;} public AlertSeverity getSeverity(){return severity;} public double getObservedValue(){return observedValue;} public double getThresholdValue(){return thresholdValue;}
    public String getSummary(){return summary;} public Instant getPendingSince(){return pendingSince;} public Instant getFiredAt(){return firedAt;} public Instant getLastObservedAt(){return lastObservedAt;}
    public Instant getResolvedAt(){return resolvedAt;} public String getAcknowledgedBy(){return acknowledgedBy;} public Instant getAcknowledgedAt(){return acknowledgedAt;} public String getAcknowledgeComment(){return acknowledgeComment;}
    public Instant getSilencedUntil(){return silencedUntil;} public String getSilenceComment(){return silenceComment;} public long getOccurrenceCount(){return occurrenceCount;} public long getVersion(){return version;}
    public Long getWorkOrderId(){return workOrderId;}
}
