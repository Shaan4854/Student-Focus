#!/usr/bin/env bash
# Tests run offline; build a small policy fixture, not the APK.
set -eu -o pipefail
P="$(cd "$(dirname "$0")/.." && pwd)"
T="${FOCUS_TOOLCHAIN:-$(dirname "$P")/studyfocus-toolchain}"
A="$T/sdk/platforms/android-35/android.jar"; K="$T/kotlin"
W="$(mktemp -d)"; trap 'rm -rf -- "$W"' EXIT
cat > "$W/StoreStub.kt" <<'KT'
package com.shaanguard.studyfocus
import android.content.Context
// Compile-only stand-in for FocusStore. Policy tests don't call Android-context entrypoints.
class FocusStore {
    val prefs: android.content.SharedPreferences get()=error("Runtime store not part of pure protocol tests")
    companion object { fun get(context:Context):FocusStore = error("Runtime store not part of pure protocol tests") }
}
KT
java -XX:ActiveProcessorCount=2 -Xmx640m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn -jvm-target 1.8 -classpath "$K/kotlin-stdlib-2.1.20.jar:$A" -d "$W/protocol.jar" "$W/StoreStub.kt" "$P/app/src/main/java/com/shaanguard/studyfocus/UpdateChecker.kt" "$P/tests/UpdateProtocolTest.kt"
java -cp "$W/protocol.jar:$K/kotlin-stdlib-2.1.20.jar:$A" com.shaanguard.studyfocus.UpdateProtocolTestKt
