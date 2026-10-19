#!/bin/sh
# Compiles the MC-free BlueMap core on its own (plus Gson) and runs its tests.
set -e
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
GSON="$(ls /opt/gradle-*/lib/gson-*.jar 2>/dev/null | head -n 1)"
if [ -z "$GSON" ]; then GSON="$(find "$HOME/.gradle" -name 'gson-2*.jar' 2>/dev/null | head -n 1)"; fi
OUT="$(mktemp -d)"
javac -cp "$OUT:$GSON" -d "$OUT" "$ROOT"/src/main/java/dev/penguteams/bluemap/core/*.java "$ROOT/tools/bluemaptest/BlueMapCoreTest.java"
java -cp "$OUT:$GSON" BlueMapCoreTest "$OUT"
rm -rf "$OUT"
