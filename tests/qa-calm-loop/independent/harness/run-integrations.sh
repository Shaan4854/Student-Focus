#!/usr/bin/env bash
# Input is an explicit source checkout; outputs never modify that checkout.
set -eu
src=$(cd "${1:?Pass source checkout}" && pwd)
here=$(cd "$(dirname "$0")" && pwd); dst=$(mktemp -d)
trap 'rm -f "$dst/independent.jar"; rmdir "$dst"' EXIT
k=${KOTLIN_CLI_JARS:?Set to the Kotlin 2.1.20 compiler jars}
lib=$(find "$k" -maxdepth 1 -name 'kotlin-stdlib-[0-9]*.jar'|head -n 1)
s="$src/app/src/main/java/com/shaanguard/studyfocus"
extra=()
for stub in Span SpanColor; do [[ ! -f "$src/tests/granular-fixtures/$stub.kt" ]] || extra+=("$src/tests/granular-fixtures/$stub.kt"); done
java -Xmx550m -XX:ActiveProcessorCount=2 -cp "$k/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 1.8 -classpath "$lib" -d "$dst/independent.jar" "$s/Core.kt" "$s/GranularClassifier.kt" "$src/tests/granular-fixtures/Node.kt" "$src/tests/granular-fixtures/Rect.kt" "${extra[@]}" "$here/IntegrationConflicts.kt"
shift
java -cp "$dst/independent.jar:$lib" com.shaanguard.studyfocus.IntegrationConflicts "${1:-415029}"
