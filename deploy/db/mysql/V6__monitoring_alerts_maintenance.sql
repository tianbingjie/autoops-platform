create table alert_rules (
    id bigint not null auto_increment primary key,
    name varchar(120) not null,
    metric varchar(30) not null,
    operator varchar(30) not null,
    threshold double not null,
    duration_seconds bigint not null,
    severity varchar(20) not null,
    environment varchar(20),
    business_unit varchar(100),
    enabled boolean not null,
    webhook_enabled boolean not null,
    created_by varchar(50) not null,
    version bigint not null default 0,
    created_at timestamp(6) not null,
    updated_at timestamp(6) not null,
    constraint uk_alert_rule_name unique(name),
    index idx_alert_rule_enabled(enabled, metric)
) engine=InnoDB default charset=utf8mb4;

create table alert_events (
    id bigint not null auto_increment primary key,
    rule_id bigint not null,
    asset_id bigint not null,
    asset_code varchar(64) not null,
    hostname varchar(253) not null,
    status varchar(20) not null,
    severity varchar(20) not null,
    observed_value double not null,
    threshold_value double not null,
    summary varchar(500) not null,
    pending_since timestamp(6) not null,
    fired_at timestamp(6),
    last_observed_at timestamp(6) not null,
    resolved_at timestamp(6),
    acknowledged_by varchar(50),
    acknowledged_at timestamp(6),
    acknowledge_comment varchar(500),
    silenced_until timestamp(6),
    silence_comment varchar(500),
    occurrence_count bigint not null,
    version bigint not null default 0,
    constraint fk_alert_event_rule foreign key(rule_id) references alert_rules(id),
    constraint fk_alert_event_asset foreign key(asset_id) references cmdb_assets(id),
    index idx_alert_event_status(status, severity, last_observed_at),
    index idx_alert_event_asset(asset_id, last_observed_at),
    index idx_alert_event_rule_asset(rule_id, asset_id, status)
) engine=InnoDB default charset=utf8mb4;

create table maintenance_windows (
    id bigint not null auto_increment primary key,
    name varchar(120) not null,
    scope_type varchar(30) not null,
    scope_value varchar(120),
    starts_at timestamp(6) not null,
    ends_at timestamp(6) not null,
    reason varchar(500) not null,
    ticket_no varchar(100),
    created_by varchar(50) not null,
    enabled boolean not null,
    version bigint not null default 0,
    created_at timestamp(6) not null,
    index idx_maintenance_active(enabled, starts_at, ends_at),
    index idx_maintenance_scope(scope_type, scope_value)
) engine=InnoDB default charset=utf8mb4;

insert into alert_rules(name,metric,operator,threshold,duration_seconds,severity,environment,business_unit,enabled,webhook_enabled,created_by,version,created_at,updated_at) values
('主机不可达','AVAILABILITY','LESS_THAN',0.5,0,'CRITICAL',null,null,true,true,'system',0,current_timestamp(6),current_timestamp(6)),
('内存使用率过高','MEMORY_USED_PERCENT','GREATER_OR_EQUAL',90,300,'WARNING',null,null,true,true,'system',0,current_timestamp(6),current_timestamp(6)),
('磁盘使用率过高','DISK_USED_PERCENT','GREATER_OR_EQUAL',85,300,'CRITICAL',null,null,true,true,'system',0,current_timestamp(6),current_timestamp(6));
