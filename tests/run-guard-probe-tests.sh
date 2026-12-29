#!/usr/bin/env sh
set -eu
D=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
S="$D/../app/src/main/java/com/shaanguard/studyfocus"
K=${KOTLIN_CLI_JARS:?point to pinned compiler jars}
LIB=$(find "$K" -maxdepth 1 -name 'kotlin-stdlib-[0-9]*.jar' | head -1)
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
java -XX:ActiveProcessorCount=2 -Xmx400m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 1.8 -classpath "$LIB" -d "$OUT/probe.jar" "$S/GuardDiagnosticProbe.kt" "$D/GuardProbeContractTest.kt"
java -cp "$OUT/probe.jar:$LIB" com.shaanguard.studyfocus.GuardProbeContractTestKt
