#!/usr/bin/env bash
set -eu -o pipefail
here="$(cd "$(dirname "$0")" && pwd)"
i="$(realpath "${FOCUS_QA_COMPILE_DIR:?unsigned compiled dir}")"
q="$(realpath "${FOCUS_ROBO_QA_HOME:?Robolectric deps and android dir}")"
t="$(realpath "${FOCUS_TOOLCHAIN:?SDK and Kotlin tools}")"
o="${FOCUS_QA_OUTPUT_DIR:?new absolute dir}"
[[ "$o" = /* && ! -e "$o" ]] || exit 2
mkdir -p "$o"
cp="$(printf '%s:' "$q"/deps/*.jar)$t/kotlin/kotlin-stdlib-2.1.20.jar:$i/app.jar:$t/sdk/platforms/android-35/android.jar"
locale="${FOCUS_QA_LOCALE:-en-rUS}"
case "$locale" in en-rUS|hi-rIN) ;; *) echo "Unsupported QA locale";exit 2;; esac
failed=0
for api in 30 35; do
 w="$o/api-$api";mkdir -p "$w/src" "$w/classes/com/android/tools"
 sed -e "s/sdk=30,/sdk=$api,/" -e "s/en-rUS-w360/$locale-w360/" "$here/UsageChoiceQA.java" >"$w/src/UsageChoiceQA.java"
 printf '%s\n' "android_merged_manifest=$i/staged/AndroidManifest.xml" "android_merged_resources=$i/staged/res" "android_merged_assets=$i/staged/assets" "android_resource_apk=$i/resources.apk" "android_custom_package=com.shaanguard.studyfocus.calm.preview.lab" >"$w/classes/com/android/tools/test_config.properties"
 sed -e "s/sdk=30,/sdk=$api,/" -e "s/en-rUS-w360/$locale-w360/" "$here/BudgetEditorQA.java" >"$w/src/BudgetEditorQA.java"
 cp "$here/../qa-round24/SelectiveJourneyQA.java" "$w/src/"
 java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -cp "$cp" -d "$w/classes" "$w/src/BudgetEditorQA.java" "$w/src/UsageChoiceQA.java" "$w/src/SelectiveJourneyQA.java"
 if ! java --add-opens=java.base/java.io=ALL-UNNAMED -XX:ActiveProcessorCount=2 -Xmx700m -Daccess.qa.sdk="$api" -Dtimer.qa.locale="$locale" -Duser.timezone=UTC -Djava.awt.headless=true -Drobolectric.offline=true -Drobolectric.dependency.dir="$q/android" -cp "$w/classes:$cp" org.junit.runner.JUnitCore BudgetEditorQA >"$w/junit.txt" 2>&1; then failed=1; fi
 printf 'API %s: ' "$api"; grep -E 'OK \(|Tests run:|FAILURES' "$w/junit.txt" || true
done
exit "$failed"
