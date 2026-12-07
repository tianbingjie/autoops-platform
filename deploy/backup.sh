#!/usr/bin/env sh
set -eu

: "${DB_PASSWORD:?DB_PASSWORD is required}"
backup_dir="${BACKUP_DIR:-./backups}"
mkdir -p "$backup_dir"
timestamp=$(date -u +%Y%m%dT%H%M%SZ)
output="$backup_dir/autoops-$timestamp.sql.gz"

docker compose exec -T -e MYSQL_PWD="$DB_PASSWORD" mysql \
  mysqldump --single-transaction --routines --triggers -uautoops autoops | gzip > "$output"
sha256sum "$output" > "$output.sha256"
echo "Backup written to $output"
