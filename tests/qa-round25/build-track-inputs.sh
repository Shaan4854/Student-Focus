#!/usr/bin/env bash
# Build only unsigned host-test inputs for an existing network-enabled install track, never an installable or signed application.
set -euo pipefail
p="$(cd "$(dirname "$0")/../.." && pwd)"
t="$(realpath "${FOCUS_TOOLCHAIN:?set pinned Android SDK 35 / Kotlin 2.1.20 root}")"
track="${1:?original or themes}"; w="${2:?fresh absolute dir}"
[[ "$track" = original || "$track" = themes ]] || exit 2
[[ "$w" = /* && ! -e "$w" ]] || exit 2
mkdir -p "$w"/{gen,rclasses,classes}
python3 "$p/tools/stage-variant.py" "$p/app/src/main" "$w/staged" "$track"
b="$t/sdk/build-tools/35.0.0"; a="$t/sdk/platforms/android-35/android.jar"; k="$t/kotlin"
"$b/aapt2" compile --dir "$w/staged/res" -o "$w/res.zip"
"$b/aapt2" link -o "$w/resources.apk" --manifest "$w/staged/AndroidManifest.xml" --custom-package com.shaanguard.studyfocus --java "$w/gen" -A "$w/staged/assets" --min-sdk-version 26 --target-sdk-version 35 --version-code 11 --version-name 0.4.5 --auto-add-overlay -I "$a" "$w/res.zip"
mapfile -t r < <(find "$w/gen" -name '*.java' | sort)
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -classpath "$a" -d "$w/rclasses" "${r[@]}"
mapfile -t kt < <(find "$w/staged/java" -name '*.kt' | sort)
java -XX:ActiveProcessorCount=3 -Xmx1100m -cp "$k/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn -jvm-target 1.8 -module-name focus -classpath "$k/kotlin-stdlib-2.1.20.jar:$a:$w/rclasses" -d "$w/classes" "${kt[@]}"
python3 - "$w" <<'PY'
import pathlib,sys,zipfile
p=pathlib.Path(sys.argv[1])
with zipfile.ZipFile(p/'app.jar','w',zipfile.ZIP_DEFLATED) as z:
 for d in ('rclasses','classes'):
  for f in sorted((p/d).rglob('*.class')):z.write(f,f.relative_to(p/d))
PY
# No DEX, signer, APK installation, or publishing.
