create table asset_import_batches (
    id varchar(36) primary key,
    created_by varchar(50) not null,
    source_filename varchar(255) not null,
    status varchar(20) not null,
    total_rows integer not null,
    valid_rows integer not null,
    invalid_rows integer not null,
    payload_json longtext not null,
    expires_at timestamp not null,
    committed_at timestamp null,
    created_at timestamp not null,
    index idx_asset_import_creator_status (created_by, status),
    index idx_asset_import_expires (expires_at)
);
