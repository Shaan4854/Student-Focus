#!/usr/bin/env bash
set -eu
P="$(cd "$(dirname "$0")/.." && pwd)"
T="${FOCUS_TOOLCHAIN:-$(dirname "$P")/studyfocus-toolchain}"
A="${ANDROID_SDK_ROOT:-$T/sdk}/platforms/android-35/android.jar"
K="${KOTLIN_LIB_DIR:-$T/kotlin}"
O="$(mktemp -d)"; trap 'rm -f "$O/clock.jar";rmdir "$O"' EXIT
BASE="$P/app/src/main/java/com/shaanguard/studyfocus"
java -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$K/kotlin-stdlib-2.1.20.jar:$A" -jvm-target 1.8 -d "$O/clock.jar" "$BASE/Core.kt" "$BASE/FocusStore.kt" "$BASE/SessionStore.kt" "$P/tests/FocusClockTest.kt"
java -cp "$O/clock.jar:$K/kotlin-stdlib-2.1.20.jar" com.shaanguard.studyfocus.FocusClockTestKt
