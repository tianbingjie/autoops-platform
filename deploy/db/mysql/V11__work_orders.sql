create table work_orders (
 id bigint not null auto_increment primary key, order_no varchar(40) not null, type varchar(30) not null,
 priority varchar(20) not null, title varchar(200) not null, description varchar(4000) not null,
 requester varchar(50) not null, assignee varchar(50), status varchar(30) not null,
 planned_start timestamp(6), planned_end timestamp(6), sla_due_at timestamp(6), related_job_id bigint,
 approved_by varchar(50), approved_at timestamp(6), resolved_at timestamp(6), closed_at timestamp(6),
 version bigint not null default 0, created_at timestamp(6) not null, updated_at timestamp(6) not null,
 constraint uk_work_order_no unique(order_no), constraint fk_work_order_job foreign key(related_job_id) references automation_jobs(id),
 index idx_work_order_status(type,status,priority), index idx_work_order_sla(status,sla_due_at)
) engine=InnoDB default charset=utf8mb4;
create table work_order_assets (
 work_order_id bigint not null, asset_id bigint not null, primary key(work_order_id,asset_id),
 constraint fk_work_order_asset_order foreign key(work_order_id) references work_orders(id),
 constraint fk_work_order_asset_asset foreign key(asset_id) references cmdb_assets(id)
) engine=InnoDB default charset=utf8mb4;
create table work_order_events (
 id bigint not null auto_increment primary key, work_order_id bigint not null, actor varchar(50) not null,
 action varchar(50) not null, comment varchar(1000), created_at timestamp(6) not null,
 constraint fk_work_order_event_order foreign key(work_order_id) references work_orders(id),
 index idx_work_order_event_time(work_order_id,created_at)
) engine=InnoDB default charset=utf8mb4;
