alter table automation_jobs
 add column max_concurrency int not null default 20,
 add column batch_size int not null default 20,
 add column failure_policy varchar(20) not null default 'STOP',
 add column retry_count int not null default 0,
 add column source_schedule_id bigint;

create table job_schedules (
 id bigint not null auto_increment primary key, name varchar(120) not null, template_id bigint not null,
 cron_expression varchar(80) not null, zone_id varchar(60) not null, asset_ids varchar(4000) not null,
 parameters_json varchar(4000) not null, reason varchar(500) not null, ticket_no varchar(100),
 window_start time, window_end time, max_concurrency int not null, batch_size int not null,
 failure_policy varchar(20) not null, retry_count int not null, enabled boolean not null,
 scope_unrestricted boolean not null, created_by varchar(50) not null, next_run_at timestamp(6),
 last_run_at timestamp(6), last_job_id bigint, last_result varchar(500), version bigint not null default 0,
 created_at timestamp(6) not null, updated_at timestamp(6) not null,
 constraint uk_job_schedule_name unique(name),
 constraint fk_job_schedule_template foreign key(template_id) references job_templates(id),
 constraint fk_job_schedule_last_job foreign key(last_job_id) references automation_jobs(id),
 index idx_job_schedule_due(enabled,next_run_at)
) engine=InnoDB default charset=utf8mb4;

alter table automation_jobs add constraint fk_automation_job_schedule foreign key(source_schedule_id) references job_schedules(id);
