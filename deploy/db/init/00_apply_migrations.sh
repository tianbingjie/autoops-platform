#!/usr/bin/env bash
set -euo pipefail

# Executed by the official MySQL entrypoint on first database initialization.
# Version sorting is required because lexical glob order places V10 before V2.
for migration in $(find /opt/autoops-migrations -maxdepth 1 -type f -name 'V*.sql' | sort -V); do
    echo "Applying AutoOps migration: $(basename "$migration")"
    MYSQL_PWD="${MYSQL_ROOT_PASSWORD}" mysql --protocol=socket -uroot "${MYSQL_DATABASE}" < "$migration"
done
