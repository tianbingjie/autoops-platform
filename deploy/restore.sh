#!/usr/bin/env sh
set -eu

if [ "$#" -ne 1 ]; then echo "usage: $0 <backup.sql.gz>" >&2; exit 2; fi
: "${DB_PASSWORD:?DB_PASSWORD is required}"
backup_file=$1
test -f "$backup_file"
test -f "$backup_file.sha256"
sha256sum -c "$backup_file.sha256"

echo "This replaces data in the target autoops database. Set CONFIRM_RESTORE=autoops to continue."
test "${CONFIRM_RESTORE:-}" = "autoops"
gzip -dc "$backup_file" | docker compose exec -T -e MYSQL_PWD="$DB_PASSWORD" mysql mysql -uautoops autoops
