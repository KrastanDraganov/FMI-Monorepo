#!/usr/bin/env bash
# Usage: scripts/run-client.sh [--host localhost] [--port 7777] [--retries 3] [< commands.txt]
set -euo pipefail

cd "$(dirname "$0")/.."

[[ -f target/parallel-dfs.jar ]] || mvn -q -B package -DskipTests

exec java -jar target/parallel-dfs.jar client "$@"
