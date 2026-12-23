#!/bin/sh
# Creates the runtime role the application connects as. It is not a superuser and owns no tables,
# so Postgres row-level security always applies to it. Migrations run as the owner instead.
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<SQL
create role ${SELVEDGE_DB_APP_USER} login password '${SELVEDGE_DB_APP_PASSWORD}';
SQL
