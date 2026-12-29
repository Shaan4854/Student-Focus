#!/usr/bin/env bash
# Build fresh unsigned package, then sign using a private local key (not included in source).
set -eu -o pipefail
# This source-only branch contains an unshipped one-way ledger migration.
# Historical version metadata and signing checks below are not a release authorization.
echo 'Source-only candidate: signing is disabled. Use tools/compile-only.sh for internal QA; a reviewed successor version and migration gate are required.' >&2
exit 78

P="$(cd "$(dirname "$0")/.." && pwd)"; T="${FOCUS_TOOLCHAIN:-$(dirname "$P")/studyfocus-toolchain}"
S="${ANDROID_SDK_ROOT:-$T/sdk}"; B="$S/build-tools/35.0.0"; A="$S/platforms/android-35/android.jar"; K="${KOTLIN_LIB_DIR:-$T/kotlin}"
O="$P/build"; W="$(mktemp -d "$P/.focus-build.XXXXXX")"; trap 'rm -rf -- "$W"' EXIT
mkdir -p "$O/outputs/apk" "$W/gen" "$W/rclasses" "$W/classes" "$W/dex"
# By default update the existing offline Lab RC. Other install tracks remain separate.
# Every track requires its own verified signer; never recreate a missing signing key.
VARIANT="${FOCUS_VARIANT:-lab-candidate}"
VERSION='0.4.5'; VERSION_CODE=11; EXPECTED_CERT=; LOCAL_PREVIEW_SIGNER=0
case "$VARIANT" in
 calm-preview)   VERSION='0.4.5-calm.2'; VERSION_CODE=2; DEST=Student-Focus-Calm-Preview-${VERSION}.apk
                 EXPECTED_CERT=8f6e72ca84708f0f217a449604f9f142562b5e9339a7d307b8d5936c796f7410 ;;
 lab-candidate) DEST=Student-Focus-Lab-RC-v${VERSION}.apk
                EXPECTED_CERT=64afe994d86b79267516fd67d2081ea531a6ab9895459c65d66c0eba274e2df6 ;;
 lab) DEST=Student-Focus-Lab-v${VERSION}.apk
      EXPECTED_CERT=e66c70e249410297201e6b1b9780430db8bedd6020a1a91810e7c2afe99de346 ;;
 themes) DEST=Student-Focus-Themes-v${VERSION}-preview.apk
         EXPECTED_CERT=d968844d17f886ba7369306c179c88834e4da786a595ab779580ea6416fde894 ;;
 original) DEST=Student-Focus-v${VERSION}.apk
           EXPECTED_CERT=e1a892d8d73b0bb349867e8ac735e54f7619424759edc14916e7a84dc72f217c ;;
 *) echo 'FOCUS_VARIANT must be lab-candidate, calm-preview, lab, themes or original' >&2; exit 2 ;;
esac
if [ "$VARIANT" = calm-preview ] && [ -z "${FOCUS_KEYSTORE:-}" ]; then
 # The new install ID is independent. Never generate a replacement for its pinned test signer.
 LOCAL_PREVIEW_SIGNER=1; KEY_HOME="$T/private/calm-preview"
 [ -s "$KEY_HOME/preview-test.p12" ] && [ -s "$KEY_HOME/preview.pass" ] || {
    echo 'Calm Preview signer unavailable; restore the matching preview key before building.' >&2; exit 1; }
elif [ "$VARIANT" != lab-candidate ]; then
 : "${FOCUS_KEYSTORE:?Existing install track: supply its matching owner-controlled signing key.}"
elif [ -z "${FOCUS_KEYSTORE:-}" ]; then
 # Retain the already-issued 0.4.1 candidate identity, never generate another.
 KEY_HOME="$T/private/hardened-lab"
 [ -s "$KEY_HOME/candidate-test.p12" ] && [ -s "$KEY_HOME/test-sign-pass" ] || {
    echo 'Existing Lab RC signer unavailable; restore matching signing material before building an update.' >&2; exit 1; }
fi
python3 "$P/tools/stage-variant.py" "$P/app/src/main" "$W/staged" "$VARIANT"
[ -s "$A" ] && [ -s "$K/kotlin-stdlib-2.1.20.jar" ] && [ -x "$B/aapt2" ] || { echo "Missing SDK 35 / Kotlin 2.1.20; run tools/bootstrap.py first." >&2; exit 1; }
"$B/aapt2" compile --dir "$W/staged/res" -o "$W/res.zip"
"$B/aapt2" link -o "$W/base.apk" --manifest "$W/staged/AndroidManifest.xml" --custom-package com.shaanguard.studyfocus --java "$W/gen" -A "$P/app/src/main/assets" --min-sdk-version 26 --target-sdk-version 35 --version-code "$VERSION_CODE" --version-name "$VERSION" --auto-add-overlay -I "$A" "$W/res.zip"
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
elif [ "$VARIANT" = calm-preview ]; then
 FOCUS_KEYSTORE="$KEY_HOME/preview-test.p12"; FOCUS_KEY_ALIAS=calm-preview
else
 # Only reached for Lab RC when the previously issued signing files exist.
 FOCUS_KEYSTORE="$KEY_HOME/candidate-test.p12"; FOCUS_KEY_ALIAS=focus
 FOCUS_KEY_PASS="$(cat "$KEY_HOME/test-sign-pass")"
fi
if [ "$LOCAL_PREVIEW_SIGNER" = 1 ]; then
 # PKCS12 uses the same password; apksigner tries the store password for the key.
 PASS_ARGS=(--ks-pass "file:$KEY_HOME/preview.pass")
else
 export FOCUS_KEY_PASS
 PASS_ARGS=(--ks-pass env:FOCUS_KEY_PASS --key-pass env:FOCUS_KEY_PASS)
fi
"$B/apksigner" sign --ks "$FOCUS_KEYSTORE" --ks-key-alias "$FOCUS_KEY_ALIAS" "${PASS_ARGS[@]}" --v4-signing-enabled false --out "$W/signed.apk" "$W/aligned.apk"
"$B/apksigner" verify --verbose --print-certs "$W/signed.apk" | tee "$W/signing-report.txt"
if [ -n "$EXPECTED_CERT" ]; then
  grep -Fqx "Number of signers: 1" "$W/signing-report.txt" || {
    echo "Refusing to produce a $VARIANT update with unexpected signer count" >&2; exit 1; }
  grep -Fqx "Signer #1 certificate SHA-256 digest: $EXPECTED_CERT" "$W/signing-report.txt" || {
    echo "Refusing to produce a $VARIANT update signed with a different certificate" >&2; exit 1; }
fi
"$B/zipalign" -c -P 16 4 "$W/signed.apk"
chmod 644 "$W/signed.apk"; mv -f "$W/signed.apk" "$O/outputs/apk/$DEST"; sha256sum "$O/outputs/apk/$DEST"
