#!/bin/bash
# The rules of the ranking on a throwaway Postgres (16 or newer). Nothing leaves this machine.
set -e
cd "$(dirname "$0")"; P=$(ls -d /usr/lib/postgresql/*/bin | tail -1); D=$(mktemp -d)
AS=; [ "$(id -u)" = 0 ] && { chown postgres "$D"; AS="runuser -u postgres --"; }
$AS "$P/initdb" -D "$D/db" -U postgres -A trust >/dev/null
$AS "$P/pg_ctl" -D "$D/db" -o "-k $D -c listen_addresses=''" -l "$D/log" -w start >/dev/null
trap '$AS "$P/pg_ctl" -D "$D/db" -m immediate stop >/dev/null; rm -rf "$D"' EXIT
psql -h "$D" -U postgres -f test.sql 2>&1 | grep -v '^ *$\|^ must\|^ refused\|^-\|^(1 row)'
exit "${PIPESTATUS[0]}"
