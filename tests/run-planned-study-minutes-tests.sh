#!/usr/bin/env sh
set -eu
D=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
S="$D/../app/src/main/java/com/shaanguard/studyfocus/PlannedStudyMinutes.kt"
O=$(mktemp -d)
trap 'rm -f "$O/check.jar"; rmdir "$O"' EXIT
if command -v kotlinc >/dev/null 2>&1;then
    kotlinc -jvm-target 1.8 -include-runtime "$S" "$D/PlannedStudyMinutesTest.kt" -d "$O/check.jar"
    java -jar "$O/check.jar"
else
    K=${KOTLIN_CLI_JARS:?Set KOTLIN_CLI_JARS to pinned Kotlin compiler directory}
    L=$(find "$K" -maxdepth 1 -name 'kotlin-stdlib-[0-9]*.jar' | head -1)
    java -XX:ActiveProcessorCount=2 -Xmx500m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 1.8 -classpath "$L" -d "$O/check.jar" "$S" "$D/PlannedStudyMinutesTest.kt"
    java -cp "$O/check.jar:$L" com.shaanguard.studyfocus.PlannedStudyMinutesTestKt
fi
