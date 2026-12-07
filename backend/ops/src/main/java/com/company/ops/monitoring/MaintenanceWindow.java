package com.company.ops.monitoring;

import com.company.ops.asset.entity.Asset;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="maintenance_windows")
public class MaintenanceWindow {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false,length=120) private String name;
    @Enumerated(EnumType.STRING) @Column(name="scope_type",nullable=false,length=30) private MaintenanceScopeType scopeType;
    @Column(name="scope_value",length=120) private String scopeValue;
    @Column(name="starts_at",nullable=false) private Instant startsAt;
    @Column(name="ends_at",nullable=false) private Instant endsAt;
    @Column(nullable=false,length=500) private String reason;
    @Column(name="ticket_no",length=100) private String ticketNo;
    @Column(name="created_by",nullable=false,length=50,updatable=false) private String createdBy;
    @Column(nullable=false) private boolean enabled;
    @Version @Column(nullable=false) private long version;
    @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
    protected MaintenanceWindow(){}
    public MaintenanceWindow(String name,MaintenanceScopeType scopeType,String scopeValue,Instant startsAt,Instant endsAt,String reason,String ticketNo,String actor){this.name=name;this.scopeType=scopeType;this.scopeValue=scopeValue;this.startsAt=startsAt;this.endsAt=endsAt;this.reason=reason;this.ticketNo=ticketNo;this.createdBy=actor;this.enabled=true;}
    @PrePersist void create(){createdAt=Instant.now();}
    public void disable(){enabled=false;}
    public boolean activeAt(Instant at){return enabled&&!startsAt.isAfter(at)&&endsAt.isAfter(at);}
    public boolean covers(Asset asset){return switch(scopeType){case ALL->true;case ASSET->scopeValue.equals(asset.getId().toString())||scopeValue.equals(asset.getAssetCode());case ENVIRONMENT->scopeValue.equals(asset.getEnvironment().name());case BUSINESS_UNIT->scopeValue.equals(asset.getBusinessUnit());};}
    public Long getId(){return id;} public String getName(){return name;} public MaintenanceScopeType getScopeType(){return scopeType;} public String getScopeValue(){return scopeValue;}
    public Instant getStartsAt(){return startsAt;} public Instant getEndsAt(){return endsAt;} public String getReason(){return reason;} public String getTicketNo(){return ticketNo;}
    public String getCreatedBy(){return createdBy;} public boolean isEnabled(){return enabled;} public long getVersion(){return version;} public Instant getCreatedAt(){return createdAt;}
}
