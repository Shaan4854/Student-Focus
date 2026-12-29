#!/usr/bin/env bash
set -eu -o pipefail
here="$(cd "$(dirname "$0")" && pwd)"
i="$(realpath "${FOCUS_QA_COMPILE_DIR:?absolute unsigned compiled dir}")"
q="$(realpath "${FOCUS_ROBO_QA_HOME:?Robolectric deps and android dir}")"
t="$(realpath "${FOCUS_TOOLCHAIN:?pinned Android and Kotlin tools}")"
o="${FOCUS_QA_OUTPUT_DIR:?new output dir}"
[[ "$o" = /* && ! -e "$o" ]] || exit 2
mkdir "$o"
cp="$(printf '%s:' "$q"/deps/*.jar)$t/kotlin/kotlin-stdlib-2.1.20.jar:$i/app.jar:$t/sdk/platforms/android-35/android.jar"
# Nine API 35 methods + one per-method API 30 fallback; both run in this JUnit call.
locale="${FOCUS_QA_LOCALE:-en-rUS}"
case "$locale" in en-rUS|hi-rIN) ;; *) exit 2;; esac
for api in 35; do
 w="$o/api-$api";mkdir -p "$w/src" "$w/classes/com/android/tools"
 sed "s/en-rUS-w360/$locale-w360/" "$here/QuietDialogQA.java" >"$w/src/QuietDialogQA.java"
 printf '%s\n' "android_merged_manifest=$i/staged/AndroidManifest.xml" "android_merged_resources=$i/staged/res" "android_merged_assets=$i/staged/assets" "android_resource_apk=$i/resources.apk" "android_custom_package=com.shaanguard.studyfocus.calm.preview.lab" >"$w/classes/com/android/tools/test_config.properties"
 java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -cp "$cp" -d "$w/classes" "$w/src/QuietDialogQA.java"
 java -Dquiet.qa.locale="$locale" -XX:ActiveProcessorCount=2 -Xmx780m -Djava.awt.headless=true -Drobolectric.offline=true -Drobolectric.dependency.dir="$q/android" -cp "$w/classes:$cp" org.junit.runner.JUnitCore QuietDialogQA | tee "$w/junit.txt"
done
