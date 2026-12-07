create table quick_commands (
    id bigint not null auto_increment primary key,
    name varchar(120) not null,
    description varchar(500) not null,
    command_text varchar(500) not null,
    working_directory varchar(500) not null,
    timeout_seconds int not null,
    shared boolean not null,
    enabled boolean not null,
    created_by varchar(50) not null,
    version bigint not null default 0,
    created_at timestamp(6) not null,
    updated_at timestamp(6) not null,
    unique key uk_quick_command_owner_name (created_by, name),
    index idx_quick_command_visibility (shared, created_by, enabled)
) engine=InnoDB default charset=utf8mb4;

alter table job_schedules add column trigger_type varchar(20) not null default 'CRON' after template_id;
alter table job_schedules modify column cron_expression varchar(80) null;
