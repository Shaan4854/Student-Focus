#!/usr/bin/env bash
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SOURCE="${1:-$ROOT}"
MODE="${2:-candidate}"
P="$ROOT/tests/session-storage-probe"
K="${KOTLIN_CLI_JARS:?Set KOTLIN_CLI_JARS to the pinned Kotlin compiler directory}"
JSON="${JSON_JAR:?Set JSON_JAR to pinned org.json 20240303 jar}"
test -f "$JSON"
echo "3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed  $JSON" | sha256sum -c -
STDLIB="$(find "$K" -maxdepth 1 -name 'kotlin-stdlib-[0-9]*.jar' | head -1)"
test -f "$STDLIB"
O="$(mktemp -d)"
trap 'rm -rf "$O"' EXIT
mkdir "$O/sql"
export FOCUS_TEST_SQL_BRIDGE="$P/sqlite_bridge.py"
export FOCUS_TEST_SQL_DIR="$O/sql"
BASE="$SOURCE/app/src/main/java/com/shaanguard/studyfocus"
# Source is copied only to temporary fixture directory. Replace wall clock calls with a
# synthetic clock, retain every other SessionStore and FocusStore method. Android UsageReader
# is excluded because it needs real OS events; this fixture tests local stores only.
python3 - "$BASE" "$O" <<'PY'
from pathlib import Path
import sys
src,out=map(Path,sys.argv[1:])
for name in ("SessionStore.kt","FocusStore.kt"):
    text=(src/name).read_text()
    if name=="FocusStore.kt":
        text=text.split("/** On-demand Android usage evidence;",1)[0]
        text="\n".join(line for line in text.splitlines() if not line.startswith(("import android.app.","import android.os.Build","import android.os.Process","import android.os.UserManager")))
    text=text.replace("System.currentTimeMillis()","FixtureClock.wall").replace("LocalDate.now()","FixtureClock.day()")
    (out/name).write_text(text)
PY
CASE=LegacyProbe
if [ "$MODE" = candidate ]; then CASE=StoreProbe; elif [ "$MODE" != legacy ]; then echo 'Unknown mode' >&2;exit 2;fi
java -Xmx550m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$STDLIB:$JSON" -jvm-target 1.8 -d "$O/probe.jar" \
 "$BASE/Core.kt" "$BASE/FocusTimerIntent.kt" "$O/SessionStore.kt" "$O/FocusStore.kt" "$P/Clock.kt" "$P/SystemClock.kt" "$P/Settings.kt" "$P/Context.kt" "$P/Cursor.kt" "$P/SQLite.kt" "$P/$CASE.kt"
java -cp "$O/probe.jar:$STDLIB:$JSON" "com.shaanguard.studyfocus.${CASE}Kt"
