#!/usr/bin/env bash
set -euo pipefail
D=$(cd "$(dirname "$0")" && pwd)
I=$(realpath "${FOCUS_QA_COMPILE_DIR:?provide exact candidate classes and resources}")
Q=$(realpath "${FOCUS_ROBO_QA_HOME:?provide deps and android jars}")
T=$(realpath "${FOCUS_TOOLCHAIN:?provide pinned SDK/Kotlin}")
W="${FOCUS_QA_OUTPUT_DIR:?provide absent absolute QA output path}"
[[ "$W" = /* && ! -e "$W" ]] || { echo "Output must be absent and absolute";exit 2; }
mkdir -p "$W/classes/com/android/tools"
cat > "$W/classes/com/android/tools/test_config.properties" <<PROP
android_merged_manifest=$I/staged/AndroidManifest.xml
android_merged_resources=$I/staged/res
android_merged_assets=$I/staged/assets
android_resource_apk=$I/resources.apk
android_custom_package=com.shaanguard.studyfocus.calm.preview.lab
PROP
C=$(printf '%s:' "$Q"/deps/*.jar)"$T/kotlin/kotlin-stdlib-2.1.20.jar:$I/app.jar:$T/sdk/platforms/android-35/android.jar"
java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -cp "$C" -d "$W/classes" "$D/PlannerRecoveryQA.java"
java --add-opens=java.base/java.io=ALL-UNNAMED -XX:ActiveProcessorCount=2 -Xmx900m -Djava.awt.headless=true -Drobolectric.offline=true -Drobolectric.dependency.dir="$Q/android" -Dqa.contract="${QA_CONTRACT:-candidate}" -cp "$W/classes:$C" org.junit.runner.JUnitCore PlannerRecoveryQA
