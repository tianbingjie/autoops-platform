create table if not exists platform_users (
    id bigint auto_increment primary key,
    username varchar(50) not null unique,
    email varchar(120) not null unique,
    password_hash varchar(255) not null,
    status varchar(20) not null,
    created_at timestamp with time zone not null,
    updated_at timestamp with time zone not null
);
create table if not exists sys_roles (id bigint auto_increment primary key, code varchar(50) not null unique, name varchar(100) not null);
create table if not exists sys_permissions (id bigint auto_increment primary key, code varchar(100) not null unique, description varchar(200) not null);
create table if not exists user_roles (user_id bigint not null references platform_users(id), role_id bigint not null references sys_roles(id), primary key (user_id, role_id));
create table if not exists role_permissions (role_id bigint not null references sys_roles(id), permission_id bigint not null references sys_permissions(id), primary key (role_id, permission_id));
create table if not exists resource_scopes (id bigint auto_increment primary key, user_id bigint not null references platform_users(id), scope_type varchar(30) not null, scope_value varchar(100) not null, unique(user_id,scope_type,scope_value));
create table if not exists cmdb_assets (
    id bigint auto_increment primary key, asset_code varchar(64) not null, hostname varchar(253) not null,
    management_ip varchar(45) not null, ssh_port integer not null, os_type varchar(40) not null,
    os_version varchar(80), environment varchar(20) not null, criticality varchar(20) not null,
    status varchar(20) not null, business_unit varchar(100) not null, owner varchar(100) not null,
    data_center varchar(100) not null, zone varchar(100), description varchar(500), version bigint not null default 0,
    created_at timestamp with time zone not null, updated_at timestamp with time zone not null,
    constraint uk_asset_code unique (asset_code), constraint uk_asset_hostname unique (hostname),
    constraint uk_asset_management_ip unique (management_ip)
);
create table if not exists cmdb_asset_tags (asset_id bigint not null references cmdb_assets(id), tag varchar(50) not null, primary key(asset_id, tag));
create table if not exists asset_import_batches (
    id varchar(36) primary key, created_by varchar(50) not null, source_filename varchar(255) not null,
    status varchar(20) not null, total_rows integer not null, valid_rows integer not null,
    invalid_rows integer not null, payload_json clob not null, expires_at timestamp with time zone not null,
    committed_at timestamp with time zone, created_at timestamp with time zone not null
);
create table if not exists cmdb_asset_credentials (
    id bigint auto_increment primary key, asset_id bigint not null references cmdb_assets(id),
    auth_type varchar(20) not null, ssh_username varchar(64) not null, encrypted_secret varchar(49152) not null,
    encrypted_passphrase varchar(2048), host_key_fingerprint varchar(100) not null,
    monitoring_enabled boolean not null, version bigint not null default 0,
    created_at timestamp with time zone not null, updated_at timestamp with time zone not null,
    constraint uk_asset_credential_asset unique(asset_id)
);
create table if not exists asset_monitor_snapshots (
    id bigint auto_increment primary key, asset_id bigint not null references cmdb_assets(id),
    availability_status varchar(20) not null, checked_at timestamp with time zone not null,
    last_seen_at timestamp with time zone, latency_ms bigint, load_one double,
    memory_used_percent double, disk_used_percent double, uptime_seconds bigint,
    status_message varchar(500), constraint uk_monitor_snapshot_asset unique(asset_id)
);
create table if not exists asset_monitor_records (
    id bigint auto_increment primary key, asset_id bigint not null references cmdb_assets(id),
    availability_status varchar(20) not null, checked_at timestamp with time zone not null,
    latency_ms bigint, load_one double, memory_used_percent double, disk_used_percent double,
    uptime_seconds bigint, status_message varchar(500)
);
create table if not exists ssh_terminal_sessions (
    id varchar(36) primary key, asset_id bigint not null references cmdb_assets(id),
    asset_code varchar(64) not null, hostname varchar(253) not null, actor varchar(50) not null,
    source_ip varchar(45) not null, status varchar(20) not null,
    started_at timestamp with time zone not null, connected_at timestamp with time zone,
    ended_at timestamp with time zone, end_reason varchar(80),
    bytes_in bigint not null default 0, bytes_out bigint not null default 0,
    recording_object_key varchar(500), recording_checksum varchar(64), recording_size_bytes bigint
);
create table if not exists alert_rules (
    id bigint auto_increment primary key, name varchar(120) not null unique, metric varchar(30) not null,
    operator varchar(30) not null, threshold double not null, duration_seconds bigint not null,
    severity varchar(20) not null, environment varchar(20), business_unit varchar(100), enabled boolean not null,
    webhook_enabled boolean not null, created_by varchar(50) not null, version bigint not null default 0,
    created_at timestamp with time zone not null, updated_at timestamp with time zone not null
);
create table if not exists alert_events (
    id bigint auto_increment primary key, rule_id bigint not null references alert_rules(id),
    asset_id bigint not null references cmdb_assets(id), asset_code varchar(64) not null, hostname varchar(253) not null,
    status varchar(20) not null, severity varchar(20) not null, observed_value double not null,
    threshold_value double not null, summary varchar(500) not null, pending_since timestamp with time zone not null,
    fired_at timestamp with time zone, last_observed_at timestamp with time zone not null,
    resolved_at timestamp with time zone, acknowledged_by varchar(50), acknowledged_at timestamp with time zone,
    acknowledge_comment varchar(500), silenced_until timestamp with time zone, silence_comment varchar(500),
    occurrence_count bigint not null, work_order_id bigint, version bigint not null default 0
);
create table if not exists maintenance_windows (
    id bigint auto_increment primary key, name varchar(120) not null, scope_type varchar(30) not null,
    scope_value varchar(120), starts_at timestamp with time zone not null, ends_at timestamp with time zone not null,
    reason varchar(500) not null, ticket_no varchar(100), created_by varchar(50) not null, enabled boolean not null,
    version bigint not null default 0, created_at timestamp with time zone not null
);
create table if not exists cmdb_applications (
 id bigint auto_increment primary key, code varchar(64) not null unique, name varchar(120) not null unique,
 owner varchar(100) not null, business_unit varchar(100) not null, status varchar(20) not null,
 description varchar(500), version bigint not null default 0, created_at timestamp with time zone not null,
 updated_at timestamp with time zone not null
);
create table if not exists cmdb_services (
 id bigint auto_increment primary key, application_id bigint not null references cmdb_applications(id),
 name varchar(120) not null, service_type varchar(50) not null, status varchar(20) not null,
 health_check_url varchar(500), description varchar(500), version bigint not null default 0,
 created_at timestamp with time zone not null, updated_at timestamp with time zone not null,
 unique(application_id,name)
);
create table if not exists cmdb_service_assets (
 service_id bigint not null references cmdb_services(id), asset_id bigint not null references cmdb_assets(id),
 primary key(service_id,asset_id)
);
create table if not exists cmdb_service_dependencies (
 service_id bigint not null references cmdb_services(id),
 depends_on_service_id bigint not null references cmdb_services(id), primary key(service_id,depends_on_service_id)
);
create table if not exists audit_logs (
    id bigint auto_increment primary key, actor varchar(50) not null, action varchar(80) not null,
    resource_type varchar(80) not null, resource_id varchar(100) not null, source_ip varchar(45) not null,
    result varchar(20) not null, details varchar(2000), created_at timestamp with time zone not null
);
create table if not exists job_runners (
    id bigint auto_increment primary key, name varchar(80) not null unique, pool_name varchar(80) not null,
    token_hash varchar(64) not null, status varchar(20) not null, last_seen_at timestamp with time zone,
    created_at timestamp with time zone not null
);
create table if not exists job_templates (
    id bigint auto_increment primary key, name varchar(100) not null unique, description varchar(500) not null,
    playbook_path varchar(255) not null, git_revision varchar(64) not null, risk_level varchar(20) not null,
    requires_approval boolean not null, allowed_parameters varchar(1000) not null, enabled boolean not null,
    created_by varchar(50) not null, version bigint not null default 0,
    created_at timestamp with time zone not null, updated_at timestamp with time zone not null
);
create table if not exists automation_jobs (
    id bigint auto_increment primary key, request_key varchar(64) not null unique,
    template_id bigint not null references job_templates(id), applicant varchar(50) not null,
    reason varchar(500) not null, ticket_no varchar(100), parameters_json varchar(4000) not null,
    status varchar(30) not null, approval_required boolean not null, approved_by varchar(50),
    approval_comment varchar(500), approved_at timestamp with time zone,
    runner_id bigint references job_runners(id), lease_token_hash varchar(64), lease_expires_at timestamp with time zone,
    started_at timestamp with time zone, finished_at timestamp with time zone, exit_code integer,
    output_excerpt varchar(4000), max_concurrency integer not null default 20, batch_size integer not null default 20,
    failure_policy varchar(20) not null default 'STOP', retry_count integer not null default 0,
    source_schedule_id bigint, version bigint not null default 0, created_at timestamp with time zone not null
);
create table if not exists job_targets (
    id bigint auto_increment primary key, job_id bigint not null references automation_jobs(id), asset_id bigint not null,
    asset_code varchar(64) not null, hostname varchar(253) not null, management_ip varchar(45) not null,
    ssh_port integer not null, unique(job_id, asset_code)
);
create table if not exists job_host_results (
    id bigint auto_increment primary key, job_id bigint not null references automation_jobs(id),
    asset_code varchar(64) not null, status varchar(20) not null, changed boolean not null,
    summary varchar(2000), finished_at timestamp with time zone not null, unique(job_id, asset_code)
);
create table if not exists job_schedules (
 id bigint auto_increment primary key, name varchar(120) not null unique,
 template_id bigint not null references job_templates(id), trigger_type varchar(20) not null default 'CRON', cron_expression varchar(80),
 zone_id varchar(60) not null, asset_ids varchar(4000) not null, parameters_json varchar(4000) not null,
 reason varchar(500) not null, ticket_no varchar(100), window_start time, window_end time,
 max_concurrency integer not null, batch_size integer not null, failure_policy varchar(20) not null,
 retry_count integer not null, enabled boolean not null, scope_unrestricted boolean not null,
 created_by varchar(50) not null, next_run_at timestamp with time zone, last_run_at timestamp with time zone,
 last_job_id bigint references automation_jobs(id), last_result varchar(500), version bigint not null default 0,
 created_at timestamp with time zone not null, updated_at timestamp with time zone not null
);
create table if not exists quick_commands (
 id bigint auto_increment primary key, name varchar(120) not null, description varchar(500) not null,
 command_text varchar(500) not null, working_directory varchar(500) not null, timeout_seconds integer not null,
 shared boolean not null, enabled boolean not null, created_by varchar(50) not null, version bigint not null default 0,
 created_at timestamp with time zone not null, updated_at timestamp with time zone not null,
 unique(created_by, name)
);
create table if not exists temporary_access_requests (
 id bigint auto_increment primary key, asset_id bigint not null references cmdb_assets(id),
 requester varchar(50) not null, starts_at timestamp with time zone not null, ends_at timestamp with time zone not null,
 reason varchar(500) not null, ticket_no varchar(100), status varchar(20) not null, reviewed_by varchar(50),
 reviewed_at timestamp with time zone, review_comment varchar(500), revoked_by varchar(50), revoked_at timestamp with time zone,
 version bigint not null default 0, created_at timestamp with time zone not null
);
create table if not exists work_orders (
 id bigint auto_increment primary key, order_no varchar(40) not null unique, type varchar(30) not null,
 priority varchar(20) not null, title varchar(200) not null, description varchar(4000) not null,
 requester varchar(50) not null, assignee varchar(50), status varchar(30) not null,
 planned_start timestamp with time zone, planned_end timestamp with time zone, sla_due_at timestamp with time zone,
 related_job_id bigint references automation_jobs(id), approved_by varchar(50), approved_at timestamp with time zone,
 resolved_at timestamp with time zone, closed_at timestamp with time zone, version bigint not null default 0,
 created_at timestamp with time zone not null, updated_at timestamp with time zone not null
);
create table if not exists work_order_assets (work_order_id bigint not null references work_orders(id),asset_id bigint not null references cmdb_assets(id),primary key(work_order_id,asset_id));
create table if not exists work_order_events (id bigint auto_increment primary key,work_order_id bigint not null references work_orders(id),actor varchar(50) not null,action varchar(50) not null,comment varchar(1000),created_at timestamp with time zone not null);
create table if not exists api_tokens (
 id bigint auto_increment primary key, user_id bigint not null references platform_users(id),
 name varchar(80) not null, token_hash varchar(64) not null unique, token_prefix varchar(16) not null,
 permissions varchar(2000) not null, expires_at timestamp with time zone, last_used_at timestamp with time zone,
 revoked_at timestamp with time zone, created_at timestamp with time zone not null
);
