#!/usr/bin/env bash
set -euo pipefail
D="$(cd "$(dirname "$0")" && pwd)"; P="$(cd "$D/../.." && pwd)"; T="${FOCUS_TOOLCHAIN:-$(dirname "$P")/studyfocus-toolchain}"; B="$T/sdk/build-tools/35.0.0"; A="$T/sdk/platforms/android-35/android.jar"; W="$(mktemp -d)"; trap 'rm -rf "$W"' EXIT
mkdir -p "$P/build/qa"
keytool -genkeypair -alias ephemeral -keystore "$W/qa.keystore" -storepass testfixture -keypass testfixture -keyalg RSA -dname 'CN=Ephemeral Test Fixture' >/dev/null 2>&1
for entry in "AndroidManifest.xml Fixture.java test-fixture" "ProbeManifest.xml UiProbe.java test-probe"; do
read -r m src out <<<"$entry"
mkdir -p "$W/$out/classes" "$W/$out/dex"
"$B/aapt2" link -o "$W/$out/app.apk" --manifest "$D/$m" --min-sdk-version 26 --target-sdk-version 35 -I "$A"
java -m jdk.compiler/com.sun.tools.javac.Main -Xlint:-options -source 8 -target 8 -classpath "$A" -d "$W/$out/classes" "$D/$src"
(cd "$W/$out/classes" && zip -qr "$W/$out/classes.jar" .)
"$B/d8" --min-api 26 --lib "$A" --output "$W/$out/dex" "$W/$out/classes.jar"; (cd "$W/$out/dex" && zip -qX "$W/$out/app.apk" classes*.dex)
"$B/zipalign" -f 4 "$W/$out/app.apk" "$W/$out/aligned.apk"
"$B/apksigner" sign --ks "$W/qa.keystore" --ks-pass pass:testfixture --v4-signing-enabled false --out "$P/build/qa/$out.apk" "$W/$out/aligned.apk"
done
