#!/usr/bin/env bash
# Builds the submission archive dist/mpr2026_KN_<FN>_Java_macOS.zip.
set -euo pipefail

FN=${1:-0MI0800653}
PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
NAME="mpr2026_KN_${FN}_Java_macOS"
OUTPUT="$PROJECT_DIR/dist/$NAME.zip"
mkdir -p "$PROJECT_DIR/dist"

cd "$PROJECT_DIR"
mvn -q -B clean verify > /dev/null

STAGING="$(mktemp -d)"
trap 'rm -rf "$STAGING"' EXIT

mkdir -p "$STAGING/$NAME"
cp -R pom.xml README.md src scripts samples docs "$STAGING/$NAME/"
rm "$STAGING/$NAME/scripts/$(basename "$0")"
cp target/parallel-dfs.jar "$STAGING/$NAME/"

rm -f "$OUTPUT"
(cd "$STAGING" && zip -qr "$OUTPUT" "$NAME" -x '*.DS_Store')

echo "Created $OUTPUT"
