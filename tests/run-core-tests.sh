#!/usr/bin/env sh
# Run from a source checkout with Kotlin CLI on PATH, or with a supplied Kotlin compiler directory.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
BUILD=$(mktemp -d)
trap 'rm -f "$BUILD/core-tests.jar"; rmdir "$BUILD"' EXIT
CORE="$ROOT/app/src/main/java/com/shaanguard/studyfocus/Core.kt"
TEST="$ROOT/tests/CoreContractTest.kt"
if command -v kotlinc >/dev/null 2>&1; then
    kotlinc "$CORE" "$TEST" -jvm-target 1.8 -include-runtime -d "$BUILD/core-tests.jar"
    java -jar "$BUILD/core-tests.jar"
elif [ -n "${KOTLIN_CLI_JARS:-}" ]; then
    STDLIB=$(find "$KOTLIN_CLI_JARS" -maxdepth 1 -name 'kotlin-stdlib-[0-9]*.jar' | head -1)
    test -f "$STDLIB" || { echo 'KOTLIN_CLI_JARS must include Kotlin stdlib' >&2; exit 1; }
    java -cp "$KOTLIN_CLI_JARS/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$STDLIB" -jvm-target 1.8 -d "$BUILD/core-tests.jar" "$CORE" "$TEST"
    java -cp "$BUILD/core-tests.jar:$STDLIB" com.shaanguard.studyfocus.CoreContractTestKt
else
    echo 'Install kotlinc or set KOTLIN_CLI_JARS to a Kotlin compiler + stdlib JAR directory.' >&2; exit 1
fi
