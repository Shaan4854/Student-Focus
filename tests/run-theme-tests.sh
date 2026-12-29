#!/usr/bin/env bash
# Actual production validation executes on JVM; native Android widget/rendering must be checked on-device.
set -eu -o pipefail
P="$(cd "$(dirname "$0")/.." && pwd)"
T="${FOCUS_TOOLCHAIN:-$(dirname "$P")/studyfocus-toolchain}"
A="${ANDROID_JAR:-${ANDROID_SDK_ROOT:-$T/sdk}/platforms/android-35/android.jar}"
K="${KOTLIN_CLI_JARS:-${KOTLIN_LIB_DIR:-$T/kotlin}}"
O="$(mktemp -d)"; trap 'rm -f "$O/theme.jar"; rmdir "$O"' EXIT
BASE="$P/app/src/main/java/com/shaanguard/studyfocus"
test -f "$A" && test -f "$K/kotlin-stdlib-2.1.20.jar" || { echo 'Set the SDK and Kotlin compiler paths' >&2; exit 1; }
java -XX:ActiveProcessorCount=2 -Xmx700m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 1.8 -classpath "$A:$K/kotlin-stdlib-2.1.20.jar" -d "$O/theme.jar" "$BASE/Core.kt" "$BASE/FocusStore.kt" "$BASE/SessionStore.kt" "$BASE/UiKit.kt" "$BASE/NativeMotion.kt" "$BASE/MotionPolicy.kt" "$BASE/SceneDecodeQueue.kt" "$P/tests/ThemeContractTest.kt"
java -cp "$O/theme.jar:$K/kotlin-stdlib-2.1.20.jar:$A" com.shaanguard.studyfocus.ThemeContractTestKt
