#!/usr/bin/env bash
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(realpath "$here/../..")"
i="$(realpath "${FOCUS_QA_COMPILE_DIR:?Compile-only output}")"
q="$(realpath "${FOCUS_ROBO_QA_HOME:?Robolectric deps and android dir}")"
t="$(realpath "${FOCUS_TOOLCHAIN:?SDK + Kotlin tools}")"
o="${FOCUS_QA_OUTPUT_DIR:?new absolute output}"
[[ "$o" = /* && ! -e "$o" ]] || exit 2
mkdir "$o"
cp="$(printf '%s:' "$q"/deps/*.jar)$t/kotlin/kotlin-stdlib-2.1.20.jar:$i/app.jar:$t/sdk/platforms/android-35/android.jar"
for api in 30 35; do
 w="$o/api-$api";mkdir -p "$w/src" "$w/classes/com/android/tools"
 sed "s/sdk=30,/sdk=$api,/" "$here/SelectedHomeFrameworkQA.java" > "$w/src/SelectedHomeFrameworkQA.java"
 printf '%s\n' "android_merged_manifest=$i/staged/AndroidManifest.xml" "android_merged_resources=$i/staged/res" "android_merged_assets=$i/staged/assets" "android_resource_apk=$i/resources.apk" "android_custom_package=com.shaanguard.studyfocus.calm.preview.lab" >"$w/classes/com/android/tools/test_config.properties"
 java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -cp "$cp" -d "$w/classes" "$root/tests/qa-round06/window-origin-native/AndroidProofOriginQA.java" "$w/src/SelectedHomeFrameworkQA.java"
 java -XX:ActiveProcessorCount=2 -Xmx780m -Djava.awt.headless=true -Drobolectric.offline=true -Drobolectric.dependency.dir="$q/android" -Dr09.baseline="${R09_BASELINE:-false}" -cp "$w/classes:$cp" org.junit.runner.JUnitCore SelectedHomeFrameworkQA | tee "$w/junit.txt"
done
