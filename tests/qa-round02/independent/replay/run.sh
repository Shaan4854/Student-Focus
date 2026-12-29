#!/usr/bin/env bash
# Reproduce the independent JVM tests on exact compiled candidate inputs. Does not build or sign APK.
set -euo pipefail
for v in ROUND02_JAR ROUND02_RESOURCES_APK ROUND02_MANIFEST ROUND02_RESOURCES ROUND02_ASSETS QA_DEPS KLIB ANDROID_JAR ROBOSDK;do
 [ -n "${!v:-}" ] || { echo "Set absolute path in $v" >&2; exit 1; }
done
test "$(sha256sum "$ROUND02_JAR"|cut -d' ' -f1)" = 32f20ae4f598e1feade794f594e009e5b89c7924ff4b66b1b48292b2a28b910d
test "$(sha256sum "$ROUND02_RESOURCES_APK"|cut -d' ' -f1)" = 33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089
HERE="$(cd "$(dirname "$0")" && pwd)"; WORK=$(mktemp -d); cd "$WORK"
mkdir -p evidence
CP="$(printf %s: "$QA_DEPS"/*.jar)$KLIB:$ROUND02_JAR:$ANDROID_JAR"
J=(java -XX:ActiveProcessorCount=2 -Xmx950m -Djava.awt.headless=true -Drobolectric.offline=true -Drobolectric.dependency.dir="$ROBOSDK")
for sdk in 30 35; do
 W="$WORK/api-$sdk"; mkdir -p "$W"/{src,testclasses/com/android/tools}
 cat >"$W/testclasses/com/android/tools/test_config.properties" <<PROPS
android_merged_manifest=$ROUND02_MANIFEST
android_merged_resources=$ROUND02_RESOURCES
android_merged_assets=$ROUND02_ASSETS
android_resource_apk=$ROUND02_RESOURCES_APK
android_custom_package=com.shaanguard.studyfocus.calm.preview.lab
PROPS
 for cls in CalmQA FlowQA NegativeQA OneMethod CompactInsightsQA; do
  sed "s/sdk=30/sdk=$sdk/" "$HERE/$cls.java" >"$W/src/$cls.java"
 done
 java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -cp "$CP" -d "$W/testclasses" "$W"/src/*.java
 for cmd in 'FlowQA flows' 'NegativeQA futureSchemaIsNotIdle' 'NegativeQA savedRuleAndNoGrant' 'CompactInsightsQA compact' 'CompactInsightsQA empty'; do
  read -r cls method <<<"$cmd"
  "${J[@]}" -cp "$W/testclasses:$CP" OneMethod "$cls" "$method"
 done
done
W="$WORK/api-30/testclasses"
java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -cp "$CP" -d "$W" "$HERE"/Framework{Rules,Usage}QA.java
"${J[@]}" -cp "$W:$CP" org.junit.runner.JUnitCore FrameworkUsageQA FrameworkRulesQA
echo "Finished native-framework JVM simulation only. Fixture working directory: $WORK"
