#!/usr/bin/env sh
# Android API >= 35 stubs are required to resolve the production Android types, not execute them.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
ANDROID_JAR=${ANDROID_JAR:-${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}/platforms/android-35/android.jar}
test -f "$ANDROID_JAR" || { echo 'Set ANDROID_JAR to the API 35 android.jar' >&2; exit 1; }
SRC="$ROOT/app/src/main/java/com/shaanguard/studyfocus"
OUT=$(mktemp -d)
trap 'rm -f "$OUT/guard.jar"; rmdir "$OUT"' EXIT
if command -v kotlinc >/dev/null 2>&1; then
    kotlinc -classpath "$ANDROID_JAR" -jvm-target 1.8 -include-runtime "$SRC/GranularClassifier.kt" "$SRC/Core.kt" "$SRC/FocusStore.kt" "$SRC/SessionStore.kt" "$SRC/GuardService.kt" "$SRC/GuardPause.kt" "$SRC/GuardDiagnosticProbe.kt" "$SRC/ProtectionState.kt" "$SRC/GuardUsageState.kt" "$SRC/StrictFocus.kt" "$SRC/UiKit.kt" "$SRC/NativeMotion.kt" "$SRC/MotionPolicy.kt" "$SRC/SceneDecodeQueue.kt" "$ROOT/tests/GuardContractTest.kt" -d "$OUT/guard.jar"
    java -cp "$OUT/guard.jar:$ANDROID_JAR" com.shaanguard.studyfocus.GuardContractTestKt
else
    test -n "${KOTLIN_CLI_JARS:-}" || { echo 'Install kotlinc or set KOTLIN_CLI_JARS' >&2; exit 1; }
    LIB=$(find "$KOTLIN_CLI_JARS" -name 'kotlin-stdlib-[0-9]*.jar' | head -1)
    java -Xmx700m -cp "$KOTLIN_CLI_JARS/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 1.8 -classpath "$ANDROID_JAR:$LIB" -d "$OUT/guard.jar" "$SRC/Core.kt" "$SRC/FocusStore.kt" "$SRC/SessionStore.kt" "$SRC/GranularClassifier.kt" "$SRC/GuardService.kt" "$SRC/GuardPause.kt" "$SRC/GuardDiagnosticProbe.kt" "$SRC/ProtectionState.kt" "$SRC/GuardUsageState.kt" "$SRC/StrictFocus.kt" "$SRC/UiKit.kt" "$SRC/NativeMotion.kt" "$SRC/MotionPolicy.kt" "$SRC/SceneDecodeQueue.kt" "$ROOT/tests/GuardContractTest.kt"
    java -cp "$OUT/guard.jar:$LIB:$ANDROID_JAR" com.shaanguard.studyfocus.GuardContractTestKt
fi
