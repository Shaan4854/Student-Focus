#!/usr/bin/env bash
set -eu
d="$(cd "$(dirname "$0")" && pwd)";r="$(realpath "$d/../../..")"
s="$r/app/src/main/java/com/shaanguard/studyfocus"
k="${KOTLIN_CLI_JARS:?pinned Kotlin/stdlib directory}"
lib="$(find "$k" -maxdepth 1 -name 'kotlin-stdlib-[0-9]*.jar' | head -1)"
o="$(mktemp -d)";trap 'rm -f "$o/fixture.jar"; rmdir "$o"' EXIT
java -XX:ActiveProcessorCount=2 -Xmx450m -cp "$k/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 1.8 -classpath "$lib" -d "$o/fixture.jar" "$s/Core.kt" "$s/GranularClassifier.kt" "$r/tests/granular-fixtures/"{Node,Rect,Span,SpanColor}.kt "$d/StructureReadQA.kt"
java -cp "$o/fixture.jar:$lib" com.shaanguard.studyfocus.StructureReadQAKt
