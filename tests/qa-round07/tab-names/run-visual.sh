#!/usr/bin/env bash
set -euo pipefail
D="$(cd "$(dirname "$0")" && pwd)"; C="$(realpath "${FOCUS_QA_COMPILE_DIR:?compiled directory with app.jar and resources.apk}")"; Q="$(realpath "${FOCUS_ROBO_QA_HOME:?contains deps and android}")"; T="$(realpath "${FOCUS_TOOLCHAIN:?pinned SDK35 and Kotlin}")"
O="${FOCUS_QA_OUTPUT_DIR:?new absolute QA output directory}"; [[ "$O" = /* && ! -e "$O" ]] || exit 2; mkdir -p "$O"
MODE="${FOCUS_QA_FIXED:-true}"; [[ "$MODE" == true || "$MODE" == false ]] || exit 2
J="$(printf '%s:' "$Q"/deps/*.jar)$T/kotlin/kotlin-stdlib-2.1.20.jar:$C/app.jar:$T/sdk/platforms/android-35/android.jar"
[ "$#" -gt 0 ] || set -- 30 35
for S in "$@"; do
 W="$O/api-$S"; mkdir -p "$W/src" "$W/classes/com/android/tools"
 sed "s/sdk=30/sdk=$S/" "$D/TabNameQA.java" > "$W/src/TabNameQA.java"
 sed "s/sdk=30/sdk=$S/" "$D/TabVisualQA.java" > "$W/src/TabVisualQA.java"
 printf '%s\n' "android_merged_manifest=$C/staged/AndroidManifest.xml" "android_merged_resources=$C/staged/res" "android_merged_assets=$C/staged/assets" "android_resource_apk=$C/resources.apk" "android_custom_package=com.shaanguard.studyfocus.calm.preview.lab" >"$W/classes/com/android/tools/test_config.properties"
 java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -cp "$J" -d "$W/classes" "$W/src/TabNameQA.java" "$W/src/TabVisualQA.java"
 if java -XX:ActiveProcessorCount=2 -Xmx850m -Djava.awt.headless=true -Drobolectric.offline=true -Drobolectric.dependency.dir="$Q/android" -Dqa.fixed="$MODE" -cp "$W/classes:$J" org.junit.runner.JUnitCore TabVisualQA >"$W/result.log" 2>&1; then
   grep -E '^SWEEP|^PIX|OK \(' "$W/result.log"
 else tail -40 "$W/result.log"; exit 1; fi
done
