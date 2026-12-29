#!/usr/bin/env sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
BUILD=$(mktemp -d)
trap 'rm -f "$BUILD/motion-tests.jar"; rmdir "$BUILD"' EXIT
SRC="$ROOT/app/src/main/java/com/shaanguard/studyfocus"
if command -v kotlinc >/dev/null 2>&1;then
    kotlinc "$SRC/MotionPolicy.kt" "$SRC/SceneDecodeQueue.kt" "$ROOT/tests/MotionPolicyTest.kt" -jvm-target 1.8 -include-runtime -d "$BUILD/motion-tests.jar"
    java -jar "$BUILD/motion-tests.jar"
elif [ -n "${KOTLIN_CLI_JARS:-}" ];then
    STDLIB=$(find "$KOTLIN_CLI_JARS" -maxdepth 1 -name 'kotlin-stdlib-[0-9]*.jar' | head -1)
    test -f "$STDLIB"
    java -cp "$KOTLIN_CLI_JARS/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$STDLIB" -jvm-target 1.8 -d "$BUILD/motion-tests.jar" "$SRC/MotionPolicy.kt" "$SRC/SceneDecodeQueue.kt" "$ROOT/tests/MotionPolicyTest.kt"
    java -cp "$BUILD/motion-tests.jar:$STDLIB" com.shaanguard.studyfocus.MotionPolicyTestKt
else
    echo "Install kotlinc or set KOTLIN_CLI_JARS." >&2;exit 1
fi
