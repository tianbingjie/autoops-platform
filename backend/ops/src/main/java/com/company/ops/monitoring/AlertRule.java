package com.company.ops.monitoring;

import com.company.ops.asset.entity.AssetEnvironment;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="alert_rules")
public class AlertRule {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false,unique=true,length=120) private String name;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=30) private AlertMetric metric;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=30) private AlertOperator operator;
    @Column(nullable=false) private double threshold;
    @Column(name="duration_seconds",nullable=false) private long durationSeconds;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private AlertSeverity severity;
    @Enumerated(EnumType.STRING) @Column(length=20) private AssetEnvironment environment;
    @Column(name="business_unit",length=100) private String businessUnit;
    @Column(nullable=false) private boolean enabled;
    @Column(name="webhook_enabled",nullable=false) private boolean webhookEnabled;
    @Column(name="created_by",nullable=false,length=50,updatable=false) private String createdBy;
    @Version @Column(nullable=false) private long version;
    @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
    @Column(name="updated_at",nullable=false) private Instant updatedAt;
    protected AlertRule(){}
    public AlertRule(String name,AlertMetric metric,AlertOperator operator,double threshold,long durationSeconds,
                     AlertSeverity severity,AssetEnvironment environment,String businessUnit,boolean enabled,
                     boolean webhookEnabled,String createdBy){this.name=name;update(metric,operator,threshold,durationSeconds,severity,environment,businessUnit,enabled,webhookEnabled);this.createdBy=createdBy;}
    public void update(AlertMetric metric,AlertOperator operator,double threshold,long durationSeconds,
                       AlertSeverity severity,AssetEnvironment environment,String businessUnit,boolean enabled,boolean webhookEnabled){this.metric=metric;this.operator=operator;this.threshold=threshold;this.durationSeconds=durationSeconds;this.severity=severity;this.environment=environment;this.businessUnit=businessUnit;this.enabled=enabled;this.webhookEnabled=webhookEnabled;}
    @PrePersist void create(){createdAt=Instant.now();updatedAt=createdAt;}
    @PreUpdate void updateTime(){updatedAt=Instant.now();}
    public Long getId(){return id;} public String getName(){return name;} public AlertMetric getMetric(){return metric;}
    public AlertOperator getOperator(){return operator;} public double getThreshold(){return threshold;} public long getDurationSeconds(){return durationSeconds;}
    public AlertSeverity getSeverity(){return severity;} public AssetEnvironment getEnvironment(){return environment;} public String getBusinessUnit(){return businessUnit;}
    public boolean isEnabled(){return enabled;} public boolean isWebhookEnabled(){return webhookEnabled;} public String getCreatedBy(){return createdBy;}
    public long getVersion(){return version;} public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
}
