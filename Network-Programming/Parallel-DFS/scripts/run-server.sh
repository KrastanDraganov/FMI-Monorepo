#!/usr/bin/env bash
# Usage: scripts/run-server.sh [--port 7777] [--workers 4] [--compute-timeout 120] ...
set -euo pipefail

cd "$(dirname "$0")/.."

[[ -f target/parallel-dfs.jar ]] || mvn -q -B package -DskipTests

exec java -Xmx"${HEAP:-6g}" -jar target/parallel-dfs.jar server "$@"
