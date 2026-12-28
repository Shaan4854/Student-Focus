#!/usr/bin/env bash
# Build fresh unsigned package, then sign using a private local key (not included in source).
set -eu -o pipefail
P="$(cd "$(dirname "$0")/.." && pwd)"; T="${FOCUS_TOOLCHAIN:-$(dirname "$P")/studyfocus-toolchain}"
S="${ANDROID_SDK_ROOT:-$T/sdk}"; B="$S/build-tools/35.0.0"; A="$S/platforms/android-35/android.jar"; K="${KOTLIN_LIB_DIR:-$T/kotlin}"
O="$P/build"; W="$(mktemp -d "$P/.focus-build.XXXXXX")"; trap 'rm -rf -- "$W"' EXIT
mkdir -p "$O/outputs/apk" "$W/gen" "$W/rclasses" "$W/classes" "$W/dex"
# The previously released signer is not in the recovered project. Default to a separate
# Themes preview package so that installing it cannot require deleting an existing app.
# Use FOCUS_VARIANT=original only with the owner-controlled matching signing key.
VARIANT="${FOCUS_VARIANT:-themes}"
case "$VARIANT" in
 lab) DEST=Student-Focus-Lab-v0.4.0.apk ;;
 themes) DEST=Student-Focus-Themes-v0.4.0-preview.apk ;;
 original)
  : "${FOCUS_KEYSTORE:?Supply your owner-controlled original signing key}"
  DEST=Student-Focus-v0.4.0.apk ;;
 *) echo 'FOCUS_VARIANT must be themes, lab or original' >&2; exit 2 ;;
esac
python3 "$P/tools/stage-variant.py" "$P/app/src/main" "$W/staged" "$VARIANT"
[ -s "$A" ] && [ -s "$K/kotlin-stdlib-2.1.20.jar" ] && [ -x "$B/aapt2" ] || { echo "Missing SDK 35 / Kotlin 2.1.20; run tools/bootstrap.py first." >&2; exit 1; }
"$B/aapt2" compile --dir "$W/staged/res" -o "$W/res.zip"
"$B/aapt2" link -o "$W/base.apk" --manifest "$W/staged/AndroidManifest.xml" --custom-package com.shaanguard.studyfocus --java "$W/gen" -A "$P/app/src/main/assets" --min-sdk-version 26 --target-sdk-version 35 --version-code 6 --version-name '0.4.0' --auto-add-overlay -I "$A" "$W/res.zip"
mapfile -t RJ < <(find "$W/gen" -name '*.java' | sort)
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -classpath "$A" -d "$W/rclasses" "${RJ[@]}"
mapfile -t KT < <(find "$W/staged/java" -name '*.kt' | sort)
java -XX:ActiveProcessorCount=3 -Xmx1400m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn -jvm-target 1.8 -module-name focus -classpath "$K/kotlin-stdlib-2.1.20.jar:$A:$W/rclasses" -d "$W/classes" "${KT[@]}"
python3 - "$W" <<'PY'
import sys,zipfile
from pathlib import Path
p=Path(sys.argv[1])
with zipfile.ZipFile(p/'app.jar','w',zipfile.ZIP_DEFLATED) as z:
 for directory in ['rclasses','classes']:
  for f in sorted((p/directory).rglob('*.class')): z.write(f,f.relative_to(p/directory))
PY
java -XX:ActiveProcessorCount=3 -Xmx1200m -cp "$T/r8/r8-8.9.35.jar" com.android.tools.r8.D8 --release --min-api 26 --lib "$A" --output "$W/dex" "$W/app.jar" "$K/kotlin-stdlib-2.1.20.jar"
(cd "$W/dex" && TZ=UTC touch -t 200001010000 classes*.dex && TZ=UTC zip -q -X "$W/base.apk" classes*.dex)
"$B/zipalign" -P 16 -f 4 "$W/base.apk" "$W/aligned.apk"
if [ -n "${FOCUS_KEYSTORE:-}" ]; then
 : "${FOCUS_KEY_PASS:?Supply FOCUS_KEY_PASS for your existing key}"; : "${FOCUS_KEY_ALIAS:?Supply FOCUS_KEY_ALIAS}"
else
 umask 077; mkdir -p "$T/private"; FOCUS_KEYSTORE="$T/private/student-focus-test.p12"; FOCUS_KEY_ALIAS=focus
 if [ ! -s "$FOCUS_KEYSTORE" ]; then
  python3 -c 'import secrets; print(secrets.token_urlsafe(32))' > "$T/private/test-sign-pass"
  FOCUS_KEY_PASS="$(cat "$T/private/test-sign-pass")"; export FOCUS_KEY_PASS
  keytool -genkeypair -alias "$FOCUS_KEY_ALIAS" -keystore "$FOCUS_KEYSTORE" -storetype PKCS12 -storepass:env FOCUS_KEY_PASS -keypass:env FOCUS_KEY_PASS -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Student Focus Themes Preview, O=Independent Study Tools, C=IN'
 fi
 FOCUS_KEY_PASS="$(cat "$T/private/test-sign-pass")"; umask 022
fi
export FOCUS_KEY_PASS
"$B/apksigner" sign --ks "$FOCUS_KEYSTORE" --ks-key-alias "$FOCUS_KEY_ALIAS" --ks-pass env:FOCUS_KEY_PASS --key-pass env:FOCUS_KEY_PASS --v4-signing-enabled false --out "$W/signed.apk" "$W/aligned.apk"
"$B/apksigner" verify --verbose --print-certs "$W/signed.apk" | tee "$W/signing-report.txt"
if [ "$VARIANT" = original ]; then
  grep -q 'Signer #1 certificate SHA-256 digest: e1a892d8d73b0bb349867e8ac735e54f7619424759edc14916e7a84dc72f217c' "$W/signing-report.txt" || { echo 'Refusing to create same-ID release signed by a different certificate' >&2; exit 1; }
fi
"$B/zipalign" -c -P 16 4 "$W/signed.apk"
chmod 644 "$W/signed.apk"; mv -f "$W/signed.apk" "$O/outputs/apk/$DEST"; sha256sum "$O/outputs/apk/$DEST"
