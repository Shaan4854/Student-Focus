#!/usr/bin/env sh
# Compiles the genuine reducer and event tracker, without Android or a network.
set -eu
D=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
S="$D/../app/src/main/java/com/shaanguard/studyfocus"
OUT=$(mktemp -d)
trap 'rm -f "$OUT/protection.jar"; rmdir "$OUT"' EXIT
if command -v kotlinc >/dev/null 2>&1; then
  kotlinc -jvm-target 1.8 -include-runtime "$S/Core.kt" "$S/ProtectionState.kt" "$D/ProtectionStateContractTest.kt" -d "$OUT/protection.jar"
  CP="$OUT/protection.jar"
else
  K=${KOTLIN_CLI_JARS:?Set KOTLIN_CLI_JARS to pinned Kotlin compiler and stdlib directory}
  LIB=$(find "$K" -maxdepth 1 -name 'kotlin-stdlib-[0-9]*.jar' | head -1)
  java -XX:ActiveProcessorCount=2 -Xmx500m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 1.8 -classpath "$LIB" -d "$OUT/protection.jar" "$S/Core.kt" "$S/ProtectionState.kt" "$D/ProtectionStateContractTest.kt"
  CP="$OUT/protection.jar:$LIB"
fi
java -cp "$CP" com.shaanguard.studyfocus.ProtectionStateContractTestKt
