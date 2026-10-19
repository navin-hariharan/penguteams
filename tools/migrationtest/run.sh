#!/bin/sh
# Compiles the Minecraft-free migration core on its own and runs its tests against fake old-mod folders.
set -e
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="$(mktemp -d)"
javac -d "$OUT" "$ROOT"/src/main/java/dev/penguteams/migration/core/*.java "$ROOT/tools/migrationtest/MigrationCoreTest.java"
java -cp "$OUT" MigrationCoreTest
rm -rf "$OUT"
