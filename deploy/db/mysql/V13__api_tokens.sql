create table api_tokens (
    id bigint auto_increment primary key,
    user_id bigint not null,
    name varchar(80) not null,
    token_hash varchar(64) not null,
    token_prefix varchar(16) not null,
    permissions varchar(2000) not null,
    expires_at timestamp null,
    last_used_at timestamp null,
    revoked_at timestamp null,
    created_at timestamp not null,
    constraint uk_api_token_hash unique (token_hash),
    constraint fk_api_token_user foreign key (user_id) references platform_users(id),
    index idx_api_tokens_user_created (user_id, created_at)
);
