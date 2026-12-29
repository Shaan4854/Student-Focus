#!/usr/bin/env bash
set -eu
P="$(cd "$(dirname "$0")/.." && pwd)"
T="${FOCUS_TOOLCHAIN:-$(dirname "$P")/studyfocus-toolchain}"
K="${KOTLIN_LIB_DIR:-$T/kotlin}"
O="$(mktemp -d)"; trap 'rm -rf "$O"' EXIT
BASE="$P/app/src/main/java/com/shaanguard/studyfocus"
java -XX:ActiveProcessorCount=2 -Xmx500m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$K/kotlin-stdlib-2.1.20.jar" -jvm-target 1.8 -d "$O/launch.jar" "$BASE/StudyLaunchPlan.kt" "$P/tests/StudyLaunchPlanTest.kt"
java -cp "$O/launch.jar:$K/kotlin-stdlib-2.1.20.jar" com.shaanguard.studyfocus.StudyLaunchPlanTestKt
