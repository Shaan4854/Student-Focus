#!/bin/bash
set -euo pipefail
D="$(cd "$(dirname "$0")" && pwd)"
if [[ -n "${FOCUS_TOOLCHAIN:-}" ]]; then SDK="$FOCUS_TOOLCHAIN/sdk"; else SDK="${ANDROID_SDK_ROOT:?Set FOCUS_TOOLCHAIN or ANDROID_SDK_ROOT to the Android 35 SDK}"; fi
B="$SDK/build-tools/35.0.0"; A="$SDK/platforms/android-35/android.jar"
[[ -x "$B/aapt2" && -f "$A" ]]
W="$(mktemp -d)";trap 'rm -rf "$W"' EXIT
mkdir -p "$W/classes" "$W/dex"
"$B/aapt2" link -o "$W/app.apk" --manifest "$D/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 35 -I "$A"
java -m jdk.compiler/com.sun.tools.javac.Main -Xlint:-options -source 8 -target 8 -classpath "$A" -d "$W/classes" "$D/ThemeProbe.java"
(cd "$W/classes" && zip -qr "$W/classes.jar" .)
"$B/d8" --min-api 26 --lib "$A" --output "$W/dex" "$W/classes.jar"
(cd "$W/dex" && zip -qX "$W/app.apk" classes*.dex)
"$B/zipalign" -f 4 "$W/app.apk" "$W/aligned.apk"
keytool -genkeypair -alias ephemeral -keystore "$W/qa.keystore" -storepass testfixture -keypass testfixture -keyalg RSA -dname 'CN=Ephemeral Visual QA' >/dev/null 2>&1
"$B/apksigner" sign --ks "$W/qa.keystore" --ks-pass pass:testfixture --v4-signing-enabled false --out "$D/theme-probe.apk" "$W/aligned.apk"
