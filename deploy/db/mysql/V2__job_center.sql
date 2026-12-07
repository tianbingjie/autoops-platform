create table job_runners (
    id bigint not null auto_increment primary key, name varchar(80) not null unique, pool_name varchar(80) not null,
    token_hash varchar(64) not null, status varchar(20) not null, last_seen_at timestamp(6),
    created_at timestamp(6) not null
) engine=InnoDB default charset=utf8mb4;

create table job_templates (
    id bigint not null auto_increment primary key, name varchar(100) not null unique, description varchar(500) not null,
    playbook_path varchar(255) not null, git_revision varchar(64) not null, risk_level varchar(20) not null,
    requires_approval boolean not null, allowed_parameters varchar(1000) not null, enabled boolean not null,
    created_by varchar(50) not null, version bigint not null default 0,
    created_at timestamp(6) not null, updated_at timestamp(6) not null
) engine=InnoDB default charset=utf8mb4;

create table automation_jobs (
    id bigint not null auto_increment primary key, request_key varchar(64) not null unique,
    template_id bigint not null, applicant varchar(50) not null, reason varchar(500) not null,
    ticket_no varchar(100), parameters_json varchar(4000) not null, status varchar(30) not null,
    approval_required boolean not null, approved_by varchar(50), approval_comment varchar(500),
    approved_at timestamp(6), runner_id bigint, lease_token_hash varchar(64), lease_expires_at timestamp(6),
    started_at timestamp(6), finished_at timestamp(6), exit_code int, output_excerpt varchar(4000),
    version bigint not null default 0, created_at timestamp(6) not null,
    foreign key(template_id) references job_templates(id), foreign key(runner_id) references job_runners(id),
    index idx_job_status_created(status, created_at), index idx_job_applicant(applicant)
) engine=InnoDB default charset=utf8mb4;

create table job_targets (
    id bigint not null auto_increment primary key, job_id bigint not null, asset_id bigint not null,
    asset_code varchar(64) not null, hostname varchar(253) not null, management_ip varchar(45) not null,
    ssh_port int not null, unique(job_id, asset_code), foreign key(job_id) references automation_jobs(id)
) engine=InnoDB default charset=utf8mb4;

create table job_host_results (
    id bigint not null auto_increment primary key, job_id bigint not null, asset_code varchar(64) not null,
    status varchar(20) not null, changed boolean not null, summary varchar(2000), finished_at timestamp(6) not null,
    unique(job_id, asset_code), foreign key(job_id) references automation_jobs(id)
) engine=InnoDB default charset=utf8mb4;
