#!/usr/bin/env bash
# Reproduces the measurements in README.md. Results go to docs/results/*.md and *.csv.
set -euo pipefail

cd "$(dirname "$0")/.."

JAR=target/parallel-dfs.jar
OUT=docs/results
MAX_THREADS=${MAX_THREADS:-$(getconf _NPROCESSORS_ONLN)}
WARMUP=${WARMUP:-3}
RUNS=${RUNS:-10}
HEAP=${HEAP:-6g}

[[ -f "$JAR" ]] || mvn -q -B package -DskipTests
mkdir -p "$OUT"

bench() {
    local name=$1
    shift
    echo "=== $name"
    java -Xms"$HEAP" -Xmx"$HEAP" -jar "$JAR" benchmark \
        --warmup "$WARMUP" --runs "$RUNS" --max-threads "$MAX_THREADS" \
        --csv "$OUT/$name.csv" --markdown "$OUT/$name.md" "$@"
}

bench random-traverse    --graph random --vertices 4000000 --edges 20000000 --mode traverse
bench grid-traverse      --graph grid --width 3000 --height 3000 --mode traverse
bench tree-traverse      --graph tree --vertices 8000000 --mode traverse
bench path-traverse      --graph path --vertices 4000000 --mode traverse
bench random-components  --graph random --vertices 4000000 --edges 20000000 --mode components
bench sparse-components  --graph random --vertices 4000000 --edges 2000000 --mode components
