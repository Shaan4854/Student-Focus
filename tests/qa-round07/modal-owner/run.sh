#!/usr/bin/env bash
set -euo pipefail
D="$(cd "$(dirname "$0")" && pwd)"
P="${FOCUS_SOURCE:?Set exact source root}"
I="${FOCUS_QA_COMPILE_DIR:?Set unsigned compile dir}"
Q="${FOCUS_ROBO_QA_HOME:?Set deps/ and android/ fixture home}"
T="${FOCUS_TOOLCHAIN:?Set pinned Kotlin/SDK home}"
O="${FOCUS_QA_OUTPUT_DIR:?Set new absolute QA output dir}"
[[ "$O" = /* && ! -e "$O" ]] || exit 2
mkdir -p "$O"
C="$(printf '%s:' "$Q"/deps/*.jar)$T/kotlin/kotlin-stdlib-2.1.20.jar:$I/app.jar:$T/sdk/platforms/android-35/android.jar"
if [ "$#" -eq 0 ];then set -- 30 35; fi
for S in "$@"; do
 W="$O/api-$S";mkdir -p "$W/src" "$W/classes/com/android/tools"
 for f in CalmQA RuleRecoveryEdgesQA OneMethod;do sed "s/sdk=30/sdk=$S/" "$P/tests/qa-round06/rule-ui/merged/$f.java" >"$W/src/$f.java";done
 sed "s/sdk=30/sdk=$S/" "$D/NestedRuleDialogQA.java" >"$W/src/NestedRuleDialogQA.java"
 cat >"$W/classes/com/android/tools/test_config.properties" <<PROPS
android_merged_manifest=$I/staged/AndroidManifest.xml
android_merged_resources=$I/staged/res
android_merged_assets=$I/staged/assets
android_resource_apk=$I/resources.apk
android_custom_package=com.shaanguard.studyfocus.calm.preview.lab
PROPS
 java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -cp "$C" -d "$W/classes" "$W"/src/*.java >"$W/javac.log" 2>&1
 for method in ${MODAL_QA_METHODS:-queuedEditorTaps}; do
  case "$method" in queuedEditorTaps|childDraftFlow|parentCancelOwnership) cls=NestedRuleDialogQA;; *) cls=RuleRecoveryEdgesQA;; esac
  java -XX:ActiveProcessorCount=2 -Xmx730m -Djava.awt.headless=true -Drobolectric.offline=true -Drobolectric.dependency.dir="$Q/android" -Dqa.closechild="${CLOSE_CHILD:-false}" -Dqa.fixed=true -Dqa.modal.fixed="${MODAL_FIXED:-false}" -cp "$W/classes:$C" OneMethod "$cls" "$method" >"$W/$method.log" 2>&1 || { tail -70 "$W/$method.log";exit 1; }
  tail -8 "$W/$method.log"
 done
done
