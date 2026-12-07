alter table ssh_terminal_sessions
 add column recording_object_key varchar(500),
 add column recording_checksum varchar(64),
 add column recording_size_bytes bigint;
