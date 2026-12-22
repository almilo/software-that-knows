#!/usr/bin/env bash
# Runs a command with an empty PostgreSQL database in a Docker container, which stops with the command.
# The database is in memory: it needs no disk space of Docker, and nothing stays.
#   ./with-database.sh <command>...      The command reads DATABASE_URL.
set -euo pipefail
container="$(docker run --rm -d --tmpfs /var/lib/postgresql/data -e POSTGRES_PASSWORD=test -p 127.0.0.1::5432 postgres:17-alpine)"
trap 'docker rm -f -v "$container" >/dev/null' EXIT
port="$(docker port "$container" 5432/tcp | sed 's/.*://')"
# The image starts the server two times; only the second one listens on TCP.
ready=false
for _ in $(seq 100); do
  if docker exec "$container" pg_isready -q -h 127.0.0.1; then ready=true; break; fi
  sleep 0.2
done
$ready || { echo "error: the database did not start" >&2; docker logs "$container" >&2 || true; exit 1; }
DATABASE_URL="postgres://postgres:test@127.0.0.1:$port/postgres" "$@"
