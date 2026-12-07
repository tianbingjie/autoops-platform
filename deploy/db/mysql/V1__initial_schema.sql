create table platform_users (
    id bigint not null auto_increment primary key,
    username varchar(50) not null unique,
    email varchar(120) not null unique,
    password_hash varchar(255) not null,
    status varchar(20) not null,
    created_at timestamp(6) not null,
    updated_at timestamp(6) not null
) engine=InnoDB default charset=utf8mb4;

create table sys_roles (id bigint not null auto_increment primary key, code varchar(50) not null unique, name varchar(100) not null) engine=InnoDB default charset=utf8mb4;
create table sys_permissions (id bigint not null auto_increment primary key, code varchar(100) not null unique, description varchar(200) not null) engine=InnoDB default charset=utf8mb4;
create table user_roles (user_id bigint not null, role_id bigint not null, primary key(user_id, role_id), foreign key(user_id) references platform_users(id), foreign key(role_id) references sys_roles(id)) engine=InnoDB;
create table role_permissions (role_id bigint not null, permission_id bigint not null, primary key(role_id, permission_id), foreign key(role_id) references sys_roles(id), foreign key(permission_id) references sys_permissions(id)) engine=InnoDB;

create table cmdb_assets (
    id bigint not null auto_increment primary key,
    asset_code varchar(64) not null, hostname varchar(253) not null, management_ip varchar(45) not null,
    ssh_port int not null, os_type varchar(40) not null, os_version varchar(80), environment varchar(20) not null,
    criticality varchar(20) not null, status varchar(20) not null, business_unit varchar(100) not null,
    owner varchar(100) not null, data_center varchar(100) not null, zone varchar(100), description varchar(500),
    version bigint not null default 0, created_at timestamp(6) not null, updated_at timestamp(6) not null,
    constraint uk_asset_code unique(asset_code), constraint uk_asset_hostname unique(hostname),
    constraint uk_asset_management_ip unique(management_ip), index idx_asset_environment_status(environment, status),
    index idx_asset_business_unit(business_unit)
) engine=InnoDB default charset=utf8mb4;

create table cmdb_asset_tags (
    asset_id bigint not null, tag varchar(50) not null, primary key(asset_id, tag),
    foreign key(asset_id) references cmdb_assets(id)
) engine=InnoDB default charset=utf8mb4;

create table audit_logs (
    id bigint not null auto_increment primary key, actor varchar(50) not null, action varchar(80) not null,
    resource_type varchar(80) not null, resource_id varchar(100) not null, source_ip varchar(45) not null,
    result varchar(20) not null, details varchar(2000), created_at timestamp(6) not null,
    index idx_audit_created_at(created_at), index idx_audit_resource(resource_type, resource_id)
) engine=InnoDB default charset=utf8mb4;
