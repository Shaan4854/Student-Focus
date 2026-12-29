#!/usr/bin/env sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
BUILD=$(mktemp -d)
trap 'rm -f "$BUILD/focus-audio-tests.jar"; rmdir "$BUILD"' EXIT
POLICY="$ROOT/app/src/main/java/com/shaanguard/studyfocus/FocusAudioPolicy.kt"
TIMER="$ROOT/app/src/main/java/com/shaanguard/studyfocus/FocusTimerIntent.kt"
TEST="$ROOT/tests/FocusAudioGateTest.kt"
if command -v kotlinc >/dev/null 2>&1; then
    kotlinc "$POLICY" "$TIMER" "$TEST" -jvm-target 1.8 -include-runtime -d "$BUILD/focus-audio-tests.jar"
    java -jar "$BUILD/focus-audio-tests.jar"
elif [ -n "${KOTLIN_CLI_JARS:-}" ]; then
    STDLIB=$(find "$KOTLIN_CLI_JARS" -maxdepth 1 -name 'kotlin-stdlib-[0-9]*.jar' | head -1)
    test -f "$STDLIB" || { echo 'KOTLIN_CLI_JARS must include Kotlin stdlib' >&2; exit 1; }
    java -cp "$KOTLIN_CLI_JARS/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$STDLIB" -jvm-target 1.8 -d "$BUILD/focus-audio-tests.jar" "$POLICY" "$TIMER" "$TEST"
    java -cp "$BUILD/focus-audio-tests.jar:$STDLIB" com.shaanguard.studyfocus.FocusAudioGateTestKt
else
    echo 'Install kotlinc or set KOTLIN_CLI_JARS to a Kotlin compiler + stdlib JAR directory.' >&2; exit 1
fi
