#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
K="${KOTLIN_CLI_JARS:?Set KOTLIN_CLI_JARS to compiler/stdlib}"
SOURCE="${1:-$ROOT}"
W="$(mktemp -d)"
trap 'rm -rf "$W"' EXIT
LIB="$K/kotlin-stdlib-2.1.20.jar"
java -XX:ActiveProcessorCount=2 -Xmx450m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn -no-stdlib -no-reflect -jvm-target 1.8 -classpath "$LIB" -d "$W/quiet.jar" "$SOURCE/app/src/main/java/com/shaanguard/studyfocus/NotificationFocus.kt" "$ROOT"/tests/quiet-port/*.kt
java -cp "$W/quiet.jar:$LIB" com.shaanguard.studyfocus.PortTestKt
