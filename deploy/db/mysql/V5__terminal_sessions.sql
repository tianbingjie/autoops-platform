create table ssh_terminal_sessions (
    id varchar(36) not null primary key,
    asset_id bigint not null,
    asset_code varchar(64) not null,
    hostname varchar(253) not null,
    actor varchar(50) not null,
    source_ip varchar(45) not null,
    status varchar(20) not null,
    started_at timestamp(6) not null,
    connected_at timestamp(6),
    ended_at timestamp(6),
    end_reason varchar(80),
    bytes_in bigint not null default 0,
    bytes_out bigint not null default 0,
    constraint fk_terminal_session_asset foreign key(asset_id) references cmdb_assets(id),
    index idx_terminal_session_status(status, started_at),
    index idx_terminal_session_actor(actor, started_at),
    index idx_terminal_session_asset(asset_id, started_at)
) engine=InnoDB default charset=utf8mb4;
