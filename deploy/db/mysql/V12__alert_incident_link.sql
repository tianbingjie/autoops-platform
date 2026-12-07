alter table alert_events add column work_order_id bigint;
alter table alert_events add constraint fk_alert_event_work_order foreign key(work_order_id) references work_orders(id);
create index idx_alert_event_work_order on alert_events(work_order_id);
