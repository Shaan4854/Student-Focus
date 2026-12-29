#!/usr/bin/env bash
set -euo pipefail
P="$(cd "$(dirname "$0")/.." && pwd)"
T="${FOCUS_TOOLCHAIN:-$(dirname "$P")/studyfocus-toolchain}"
S="${ANDROID_SDK_ROOT:-$T/sdk}"
K="${KOTLIN_LIB_DIR:-$T/kotlin}"
W="$(mktemp -d)"
trap 'rm -rf "$W"' EXIT
cat > "$W/ActivityStub.kt" <<'EOS'
package com.shaanguard.studyfocus
class MainActivity: android.app.Activity()
EOS
java -XX:ActiveProcessorCount=2 -Xmx1000m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 1.8 \
 -classpath "$K/kotlin-stdlib-2.1.20.jar:$S/platforms/android-35/android.jar" -d "$W" \
 "$P/app/src/main/java/com/shaanguard/studyfocus/NotificationFocus.kt" "$P/tests/QuietControlTest.kt" "$W/ActivityStub.kt"
java -cp "$W:$K/kotlin-stdlib-2.1.20.jar" com.shaanguard.studyfocus.QuietControlTestKt
