#!/usr/bin/env sh
# Isolated, deterministic short-form boundary and conflict matrix (no network or phone).
set -eu
D=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
S="$D/../app/src/main/java/com/shaanguard/studyfocus"
OUT=$(mktemp -d)
trap 'rm -f "$OUT/fixture.jar"; rmdir "$OUT"' EXIT
if command -v kotlinc >/dev/null 2>&1; then
  kotlinc -jvm-target 1.8 -include-runtime "$S/Core.kt" "$S/GranularClassifier.kt" \
    "$D/granular-fixtures/Node.kt" "$D/granular-fixtures/Rect.kt" "$D/granular-fixtures/Span.kt" "$D/granular-fixtures/SpanColor.kt" "$D/short-form-proof/ShortFormProof.kt" -d "$OUT/fixture.jar"
  CP="$OUT/fixture.jar"
else
  K=${KOTLIN_CLI_JARS:?Set KOTLIN_CLI_JARS to the pinned Kotlin compiler and stdlib directory}
  LIB=$(find "$K" -maxdepth 1 -name 'kotlin-stdlib-[0-9]*.jar' | head -1)
  java -XX:ActiveProcessorCount=2 -Xmx600m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
    -no-reflect -no-stdlib -jvm-target 1.8 -classpath "$LIB" -d "$OUT/fixture.jar" "$S/Core.kt" "$S/GranularClassifier.kt" \
    "$D/granular-fixtures/Node.kt" "$D/granular-fixtures/Rect.kt" "$D/granular-fixtures/Span.kt" "$D/granular-fixtures/SpanColor.kt" "$D/short-form-proof/ShortFormProof.kt"
  CP="$OUT/fixture.jar:$LIB"
fi
java -cp "$CP" com.shaanguard.studyfocus.ShortFormProofKt
