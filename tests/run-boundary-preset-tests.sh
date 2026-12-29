#!/usr/bin/env bash
set -euo pipefail
P="$(cd "$(dirname "$0")/.." && pwd)"
T="${FOCUS_TOOLCHAIN:-$(dirname "$P")/studyfocus-toolchain}"
K="${KOTLIN_LIB_DIR:-$T/kotlin}"
W="$(mktemp -d)"
trap 'rm -rf "$W"' EXIT
SRC="$P/app/src/main/java/com/shaanguard/studyfocus"
java -XX:ActiveProcessorCount=2 -Xmx900m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 1.8  -classpath "$K/kotlin-stdlib-2.1.20.jar" -d "$W" "$SRC/Core.kt" "$SRC/BoundaryPresets.kt" "$SRC/PlannerOverlap.kt" "$P/tests/BoundaryPresetsTest.kt"
java -cp "$W:$K/kotlin-stdlib-2.1.20.jar" com.shaanguard.studyfocus.BoundaryPresetsTestKt
