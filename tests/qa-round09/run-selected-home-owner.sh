#!/usr/bin/env bash
# Usage: bash run-selected-home-owner.sh REPO_ROOT [--expect-round08] [CLASSIFIER_OVERRIDE]
set -euo pipefail
root=$(realpath "$1"); mode=${2:---candidate}; here=$(cd "$(dirname "$0")" && pwd)
s="$root/app/src/main/java/com/shaanguard/studyfocus"; classifier=${3:-"$s/GranularClassifier.kt"}
case "$mode" in --expect-round08|--candidate) ;; *) exit 2;; esac
k=${KOTLIN_CLI_JARS:?Path to pinned Kotlin compiler jars}; lib=$(find "$k" -name 'kotlin-stdlib-[0-9]*.jar' -print -quit)
o=$(mktemp -d); trap 'rm -f "$o/fixture.jar"; rmdir "$o"' EXIT
f="$root/tests/granular-fixtures"
java -XX:ActiveProcessorCount=1 -Xmx400m -cp "$k/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 1.8 -classpath "$lib" -d "$o/fixture.jar" "$s/Core.kt" "$classifier" "$f/Rect.kt" "$f/Node.kt" "$f/Span.kt" "$f/SpanColor.kt" "$here/SelectedHomeOwner.kt"
java -XX:ActiveProcessorCount=1 -Xmx192m -cp "$o/fixture.jar:$lib" com.shaanguard.studyfocus.SelectedHomeOwnerKt "$mode"
