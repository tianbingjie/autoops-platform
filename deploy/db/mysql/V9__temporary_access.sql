create table temporary_access_requests (
 id bigint not null auto_increment primary key, asset_id bigint not null, requester varchar(50) not null,
 starts_at timestamp(6) not null, ends_at timestamp(6) not null, reason varchar(500) not null,
 ticket_no varchar(100), status varchar(20) not null, reviewed_by varchar(50), reviewed_at timestamp(6),
 review_comment varchar(500), revoked_by varchar(50), revoked_at timestamp(6), version bigint not null default 0,
 created_at timestamp(6) not null, constraint fk_access_request_asset foreign key(asset_id) references cmdb_assets(id),
 index idx_access_request_requester(requester,status,created_at),
 index idx_access_request_active(asset_id,requester,status,starts_at,ends_at)
) engine=InnoDB default charset=utf8mb4;
