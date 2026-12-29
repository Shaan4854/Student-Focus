#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SOURCE="${1:-$ROOT}";K="${KOTLIN_CLI_JARS:?Set KOTLIN_CLI_JARS}"
W="$(mktemp -d)";trap 'rm -rf "$W"' EXIT
LIB="$K/kotlin-stdlib-2.1.20.jar"
python3 "$ROOT/tests/admin-platform/prepare.py" "$SOURCE" "$W"
S="$SOURCE/app/src/main/java/com/shaanguard/studyfocus"
java -XX:ActiveProcessorCount=2 -Xmx500m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn -no-stdlib -no-reflect -jvm-target 1.8 -classpath "$LIB" -d "$W/admin.jar" "$S/Platform.kt" "$S/GuardPause.kt" "$S/ProtectionStatus.kt" "$S/ProtectionState.kt" "$S/Core.kt" "$ROOT"/tests/admin-platform/*.kt "$W"/*.kt
java -cp "$W/admin.jar:$LIB" com.shaanguard.studyfocus.AdminPortTestKt
