#!/usr/bin/env bash
set -eu -o pipefail
D="$(cd "$(dirname "$0")" && pwd)"
I="$(realpath "${FOCUS_QA_COMPILE_DIR:?Provide exact unsigned compile directory}")"
Q="$(realpath "${FOCUS_ROBO_QA_HOME:?Provide Robolectric fixture deps/ and android/ directories}")"
T="$(realpath "${FOCUS_TOOLCHAIN:?Provide pinned SDK/Kotlin toolchain}")"
O="${FOCUS_QA_OUTPUT_DIR:?Provide new absolute output directory}"
[[ "$O" = /* && ! -e "$O" && ! -L "$O" ]] || { echo "Use a new absolute QA output directory" >&2; exit 2; }
mkdir "$O"
[ "$(sha256sum "$I/app.jar"|cut -d' ' -f1)" = 16cc892d87530b77538d65e52818810a99f2299f60e1bb95afc1e1413f3d2790 ]
[ "$(sha256sum "$I/resources.apk"|cut -d' ' -f1)" = 33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089 ]
C="$(printf '%s:' "$Q"/deps/*.jar)$T/kotlin/kotlin-stdlib-2.1.20.jar:$I/app.jar:$T/sdk/platforms/android-35/android.jar"
[ "$#" -gt 0 ] || set -- 30 35
for S in "$@"; do
 W="$O/api-$S";mkdir -p "$W/src" "$W/classes/com/android/tools"
 sed "s/sdk=30/sdk=$S/" "$D/AndroidProofOriginQA.java" >"$W/src/AndroidProofOriginQA.java"
 cat >"$W/classes/com/android/tools/test_config.properties" <<PROPS
android_merged_manifest=$I/staged/AndroidManifest.xml
android_merged_resources=$I/staged/res
android_merged_assets=$I/staged/assets
android_resource_apk=$I/resources.apk
android_custom_package=com.shaanguard.studyfocus.calm.preview.lab
PROPS
 java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -cp "$C" -d "$W/classes" "$W"/src/*.java >"$O/compile-api-$S.log" 2>&1
 if java -XX:ActiveProcessorCount=2 -Xmx850m -Djava.awt.headless=true -Drobolectric.offline=true -Drobolectric.dependency.dir="$Q/android" -Dstudentfocus.test.contract=candidate -cp "$W/classes:$C" org.junit.runner.JUnitCore AndroidProofOriginQA >"$O/native-api-$S.log" 2>&1;then
   echo "PASS API$S";tail -5 "$O/native-api-$S.log"
 else
   echo "FAIL API$S";tail -45 "$O/native-api-$S.log";exit 1
 fi
done
