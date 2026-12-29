#!/usr/bin/env bash
# JVM test dependency ONLY, not bundled in Android APK. Supply org.json 20240303.
set -eu -o pipefail
P="$(cd "$(dirname "$0")/.." && pwd)"
T="${FOCUS_TOOLCHAIN:-$(dirname "$P")/studyfocus-toolchain}"
A="${ANDROID_JAR:-${ANDROID_SDK_ROOT:-$T/sdk}/platforms/android-35/android.jar}"
K="${KOTLIN_CLI_JARS:-${KOTLIN_LIB_DIR:-$T/kotlin}}"
JSON="${JSON_JAR:?Supply org.json:json:20240303 for JVM parser tests}"
echo "3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed  $JSON" | sha256sum -c -
O="$(mktemp -d)"; trap 'rm -f "$O/update.jar";rmdir "$O"' EXIT
SRC="$P/app/src/main/java/com/shaanguard/studyfocus"
LIB="$K/kotlin-stdlib-2.1.20.jar"
java -XX:ActiveProcessorCount=2 -Xmx700m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 1.8 -classpath "$JSON:$A:$LIB" -d "$O/update.jar" "$SRC/Core.kt" "$SRC/FocusStore.kt" "$SRC/SessionStore.kt" "$SRC/UpdateChecker.kt" "$P/tests/UpdateResponseRegression.kt"
java -cp "$O/update.jar:$JSON:$A:$LIB" com.shaanguard.studyfocus.UpdateResponseRegressionKt
