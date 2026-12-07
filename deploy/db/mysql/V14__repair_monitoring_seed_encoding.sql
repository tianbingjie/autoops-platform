set names utf8mb4;

-- Repair the three V6 built-in rule names if an older mysql client imported the UTF-8
-- migration while advertising latin1. Match stable semantic fields instead of row IDs.
update alert_rules set name='主机不可达'
where created_by='system' and metric='AVAILABILITY' and operator='LESS_THAN' and threshold=0.5;

update alert_rules set name='内存使用率过高'
where created_by='system' and metric='MEMORY_USED_PERCENT' and operator='GREATER_OR_EQUAL' and threshold=90;

update alert_rules set name='磁盘使用率过高'
where created_by='system' and metric='DISK_USED_PERCENT' and operator='GREATER_OR_EQUAL' and threshold=85;

-- Existing event summaries embed the rule name, so rebuild them from normalized columns.
update alert_events event
join alert_rules rule on rule.id=event.rule_id
set event.summary=concat(rule.name, ': ', event.hostname, ' 当前值 ',
    format(event.observed_value, 2), '，阈值 ', format(event.threshold_value, 2));
