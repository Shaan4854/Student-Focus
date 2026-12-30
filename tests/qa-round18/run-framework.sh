#!/usr/bin/env bash
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
i="$(realpath "${FOCUS_QA_COMPILE_DIR:?unsigned compiled dir}")"
q="$(realpath "${FOCUS_ROBO_QA_HOME:?Robolectric deps and android dir}")"
t="$(realpath "${FOCUS_TOOLCHAIN:?SDK and Kotlin tools}")"
o="${FOCUS_QA_OUTPUT_DIR:?new absolute dir}"
[[ "$o" = /* && ! -e "$o" ]] || exit 2
variant="${FOCUS_QA_TRACK:?calm-preview , lab-candidate or lab}"
case "$variant" in
 calm-preview) pkg=com.shaanguard.studyfocus.calm.preview.lab;label='Student Focus Calm Preview';vers=0.4.5-calm.2;code=2;;
 lab-candidate) pkg=com.shaanguard.studyfocus.hardened.lab;label='Student Focus Lab RC';vers=0.4.5;code=11;;
 lab) pkg=com.shaanguard.studyfocus.lab;label='Student Focus Lab';vers=0.4.5;code=11;;
 *) exit 2;;
esac
mkdir "$o"
cp="$(printf '%s:' "$q"/deps/*.jar)$t/kotlin/kotlin-stdlib-2.1.20.jar:$i/app.jar:$t/sdk/platforms/android-35/android.jar"
# Validate tested artifact independently of the app's identity code and of the test PM.
"$t/sdk/build-tools/35.0.0/aapt2" dump badging "$i/resources.apk" > "$o/badging.txt"
grep -F "name='$pkg' versionCode='$code' versionName='$vers'" "$o/badging.txt" >/dev/null
grep -Fx "application-label:'$label'" "$o/badging.txt" >/dev/null
failed=0
for api in 30 35; do
 w="$o/api-$api";mkdir -p "$w/src" "$w/classes/com/android/tools"
 sed "s/sdk=30,/sdk=$api,/" "$here/BuildIdentityQA.java" >"$w/src/BuildIdentityQA.java"
 printf '%s\n' "android_merged_manifest=$i/staged/AndroidManifest.xml" "android_merged_resources=$i/staged/res" "android_merged_assets=$i/staged/assets" "android_resource_apk=$i/resources.apk" "android_custom_package=$pkg" >"$w/classes/com/android/tools/test_config.properties"
 java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -cp "$cp" -d "$w/classes" "$w/src/BuildIdentityQA.java"
 if ! java --add-opens=java.base/java.io=ALL-UNNAMED -XX:ActiveProcessorCount=2 -Xmx720m -Dbuild.qa.package="$pkg" "-Dbuild.qa.label=$label" -Dbuild.qa.version="$vers" -Dbuild.qa.code="$code" -Duser.timezone=UTC -Djava.awt.headless=true -Drobolectric.offline=true -Drobolectric.dependency.dir="$q/android" -cp "$w/classes:$cp" org.junit.runner.JUnitCore BuildIdentityQA >"$w/junit.txt" 2>&1; then failed=1; fi
 printf 'API %s: ' "$api"; grep -E 'Identity layout|OK \(|Tests run:|FAILURES' "$w/junit.txt" || true
done
exit "$failed"
