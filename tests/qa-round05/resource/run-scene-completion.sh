#!/usr/bin/env bash
# Public tooling: Robolectric 4.15.1 from Maven, JUnit4, pinned Kotlin and SDK35.
# Runs two simulated API levels, not an emulator or retail app. Pass matching merged
# test_config.properties for the target compiled classes/resources.
set -eu
for var in QA_DEPS KLIB PLATFORM_JAR ANDROID_JAR ROBOSDK PROPS; do test -n "${!var:-}" || { echo "Set $var" >&2; exit 1; }; done
here=$(cd "$(dirname "$0")" && pwd); out=$(mktemp -d)
mkdir -p "$out/com/android/tools"; cp "$PROPS" "$out/com/android/tools/test_config.properties"
cp=$(printf '%s:' "$QA_DEPS"/*.jar)"$KLIB:$PLATFORM_JAR:$ANDROID_JAR"
java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -classpath "$cp" -d "$out" "$here/SceneCompletionQA.java"
java --add-opens=java.base/java.io=ALL-UNNAMED -XX:ActiveProcessorCount=2 -Xmx900m -Djava.awt.headless=true -Dstudentfocus.test.contract="${QA_CONTRACT:-candidate}" -Drobolectric.offline=true -Drobolectric.dependency.dir="$ROBOSDK" -cp "$out:$cp" org.junit.runner.JUnitCore SceneCompletionQA
