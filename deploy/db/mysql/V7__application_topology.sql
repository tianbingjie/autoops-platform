create table cmdb_applications (
 id bigint not null auto_increment primary key, code varchar(64) not null, name varchar(120) not null,
 owner varchar(100) not null, business_unit varchar(100) not null, status varchar(20) not null,
 description varchar(500), version bigint not null default 0, created_at timestamp(6) not null, updated_at timestamp(6) not null,
 constraint uk_application_code unique(code), constraint uk_application_name unique(name)
) engine=InnoDB default charset=utf8mb4;
create table cmdb_services (
 id bigint not null auto_increment primary key, application_id bigint not null, name varchar(120) not null,
 service_type varchar(50) not null, status varchar(20) not null, health_check_url varchar(500), description varchar(500),
 version bigint not null default 0, created_at timestamp(6) not null, updated_at timestamp(6) not null,
 constraint fk_service_application foreign key(application_id) references cmdb_applications(id),
 constraint uk_service_application_name unique(application_id,name)
) engine=InnoDB default charset=utf8mb4;
create table cmdb_service_assets (
 service_id bigint not null, asset_id bigint not null, primary key(service_id,asset_id),
 constraint fk_service_asset_service foreign key(service_id) references cmdb_services(id),
 constraint fk_service_asset_asset foreign key(asset_id) references cmdb_assets(id)
) engine=InnoDB default charset=utf8mb4;
create table cmdb_service_dependencies (
 service_id bigint not null, depends_on_service_id bigint not null, primary key(service_id,depends_on_service_id),
 constraint fk_service_dependency_source foreign key(service_id) references cmdb_services(id),
 constraint fk_service_dependency_target foreign key(depends_on_service_id) references cmdb_services(id)
) engine=InnoDB default charset=utf8mb4;
