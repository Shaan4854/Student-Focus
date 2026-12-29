#!/usr/bin/env bash
# Independent elapsed-minute schedule oracle on production Core.kt (no device).
set -euo pipefail
P="$(cd "$(dirname "$0")/.." && pwd)"
K="${KOTLIN_CLI_JARS:?Set KOTLIN_CLI_JARS to pinned compiler/stdlib directory}"
LIB="$K/kotlin-stdlib-2.1.20.jar"
W=$(mktemp -d)
trap 'rm -f "$W/schedule.jar"; rmdir "$W"' EXIT
java -XX:ActiveProcessorCount=2 -Xmx500m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 1.8 -classpath "$LIB" -d "$W/schedule.jar" "$P/app/src/main/java/com/shaanguard/studyfocus/Core.kt" "$P/tests/ScheduleStress.kt"
java -XX:ActiveProcessorCount=2 -Xmx400m -cp "$W/schedule.jar:$LIB" com.shaanguard.studyfocus.ScheduleStressKt
