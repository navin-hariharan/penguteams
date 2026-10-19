#!/bin/sh
# Compiles the Minecraft-free web classes (dev.penguteams.web.server / .map / .api) on their own and runs
# tools/webtest/WebTest.java against them over real HTTP, then tools/webtest/mock_test.py against tools/web_mock.py.
# Needs a JDK 21 and a Gson jar (Minecraft ships Gson; pass GSON_JAR=/path/to/gson.jar if it isn't found automatically).
set -e
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
GSON=${GSON_JAR:-$(ls /opt/gradle-*/lib/gson-*.jar ~/.gradle/caches/modules-2/files-2.1/com.google.code.gson/gson/*/*/gson-*.jar 2>/dev/null | head -n 1)}
STUBS=$(mktemp -d)
OUT=$(mktemp -d)
trap 'rm -rf "$STUBS" "$OUT"' EXIT
[ -n "$GSON" ] || { echo "No gson jar found; set GSON_JAR" >&2; exit 2; }
# @Nullable is the only non-JDK, non-Gson annotation the core uses
mkdir -p "$STUBS/org/jetbrains/annotations"
cat > "$STUBS/org/jetbrains/annotations/Nullable.java" <<'EOF'
package org.jetbrains.annotations;
import java.lang.annotation.*;
@Retention(RetentionPolicy.CLASS) @Target({ElementType.METHOD, ElementType.FIELD, ElementType.PARAMETER, ElementType.LOCAL_VARIABLE, ElementType.TYPE_USE})
public @interface Nullable {}
EOF
SRC="$ROOT/src/main/java/dev/penguteams/web"
javac -nowarn -encoding UTF-8 -d "$OUT" -cp "$GSON" "$STUBS/org/jetbrains/annotations/Nullable.java" \
    "$SRC"/server/*.java "$SRC"/map/*.java "$SRC"/api/*.java "$ROOT/tools/webtest/WebTest.java"
java -Djava.awt.headless=true -cp "$OUT:$GSON" WebTest "$ROOT/src/main/resources/web"
# trust / claim-list endpoints and pages against the stdlib mock (UI part needs Playwright + Chromium;
# skipped automatically when missing, or with WEBTEST_NO_UI=1)
if command -v python3 >/dev/null 2>&1; then
    python3 "$ROOT/tools/webtest/mock_test.py" ${WEBTEST_NO_UI:+--no-ui}
else
    echo "python3 not found: skipping tools/webtest/mock_test.py" >&2
fi
