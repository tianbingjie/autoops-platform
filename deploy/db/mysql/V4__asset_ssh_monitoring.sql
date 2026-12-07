create table cmdb_asset_credentials (
    id bigint not null auto_increment primary key,
    asset_id bigint not null,
    auth_type varchar(20) not null,
    ssh_username varchar(64) not null,
    encrypted_secret varchar(49152) character set ascii not null,
    encrypted_passphrase varchar(2048),
    host_key_fingerprint varchar(100) not null,
    monitoring_enabled boolean not null,
    version bigint not null default 0,
    created_at timestamp(6) not null,
    updated_at timestamp(6) not null,
    constraint uk_asset_credential_asset unique(asset_id),
    constraint fk_asset_credential_asset foreign key(asset_id) references cmdb_assets(id)
) engine=InnoDB default charset=utf8mb4;

create table asset_monitor_snapshots (
    id bigint not null auto_increment primary key,
    asset_id bigint not null,
    availability_status varchar(20) not null,
    checked_at timestamp(6) not null,
    last_seen_at timestamp(6),
    latency_ms bigint,
    load_one double,
    memory_used_percent double,
    disk_used_percent double,
    uptime_seconds bigint,
    status_message varchar(500),
    constraint uk_monitor_snapshot_asset unique(asset_id),
    constraint fk_monitor_snapshot_asset foreign key(asset_id) references cmdb_assets(id),
    index idx_monitor_snapshot_status(availability_status, checked_at)
) engine=InnoDB default charset=utf8mb4;

create table asset_monitor_records (
    id bigint not null auto_increment primary key,
    asset_id bigint not null,
    availability_status varchar(20) not null,
    checked_at timestamp(6) not null,
    latency_ms bigint,
    load_one double,
    memory_used_percent double,
    disk_used_percent double,
    uptime_seconds bigint,
    status_message varchar(500),
    constraint fk_monitor_record_asset foreign key(asset_id) references cmdb_assets(id),
    index idx_monitor_record_asset_time(asset_id, checked_at),
    index idx_monitor_record_checked_at(checked_at)
) engine=InnoDB default charset=utf8mb4;
