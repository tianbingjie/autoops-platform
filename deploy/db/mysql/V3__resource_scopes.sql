create table resource_scopes (
    id bigint not null auto_increment primary key, user_id bigint not null,
    scope_type varchar(30) not null, scope_value varchar(100) not null,
    unique(user_id, scope_type, scope_value), foreign key(user_id) references platform_users(id),
    index idx_scope_user(user_id)
) engine=InnoDB default charset=utf8mb4;
