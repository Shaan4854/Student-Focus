#!/usr/bin/env bash
set -euo pipefail
P=$(cd "$(dirname "$0")/.." && pwd)
if [ "$#" -ne 1 ] || [[ "$1" != /* ]]; then
  echo 'Provide one new absolute QA output directory; no signing is performed.' >&2
  exit 2
fi
W="$1"
[ ! -e "$W" ] && [ ! -L "$W" ] || { echo 'Refusing to overwrite an existing QA directory.' >&2; exit 2; }
T=$(realpath "${FOCUS_TOOLCHAIN:-$(dirname "$P")/studyfocus-toolchain}")
S="$T/sdk"; B="$S/build-tools/35.0.0"; A="$S/platforms/android-35/android.jar"; K="$T/kotlin"
[ -s "$A" ] && [ -s "$K/kotlin-stdlib-2.1.20.jar" ] && [ -x "$B/aapt2" ] || { echo 'Pinned SDK/Kotlin toolchain unavailable.' >&2; exit 1; }
mkdir "$W"
mkdir "$W"/{gen,rclasses,classes,dex}

find "$P/app" "$P/tools" -type f -not -path '*/__pycache__/*' -print0 | sort -z | xargs -0 sha256sum > "$W/production-before.txt"
python3 "$P/tools/stage-variant.py" "$P/app/src/main" "$W/staged" calm-preview
"$B/aapt2" compile --dir "$W/staged/res" -o "$W/res.zip"
"$B/aapt2" link -o "$W/resources.apk" --manifest "$W/staged/AndroidManifest.xml" --custom-package com.shaanguard.studyfocus --java "$W/gen" -A "$P/app/src/main/assets" --min-sdk-version 26 --target-sdk-version 35 --version-code 2 --version-name 0.4.5-calm.2 --auto-add-overlay -I "$A" "$W/res.zip"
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
sha256sum "$W/app.jar" "$W/resources.apk" > "$W/qa-hashes.txt"
touch "$W/HOST_INPUTS_READY"
cp "$W/resources.apk" "$W/base.apk"
java -XX:ActiveProcessorCount=3 -Xmx1200m -cp "$T/r8/r8-8.9.35.jar" com.android.tools.r8.D8 --release --min-api 26 --lib "$A" --output "$W/dex" "$W/app.jar" "$K/kotlin-stdlib-2.1.20.jar"
(cd "$W/dex" && TZ=UTC touch -t 200001010000 classes*.dex && TZ=UTC zip -q -X "$W/base.apk" classes*.dex)
"$B/zipalign" -P 16 -f 4 "$W/base.apk" "$W/INTERNAL-UNSIGNED-DO-NOT-INSTALL.apk"
"$B/zipalign" -c -P 16 4 "$W/INTERNAL-UNSIGNED-DO-NOT-INSTALL.apk"
python3 "$P/tests/verify_packaged_platform.py" --calm-preview "$B/aapt2" "$W/INTERNAL-UNSIGNED-DO-NOT-INSTALL.apk"
unzip -t "$W/INTERNAL-UNSIGNED-DO-NOT-INSTALL.apk" | tail -1
sha256sum -c "$W/production-before.txt" > "$W/freeze-check.txt"
sha256sum "$W/INTERNAL-UNSIGNED-DO-NOT-INSTALL.apk" "$W/dex"/*.dex; cat "$W/qa-hashes.txt"; touch "$W/UNSIGNED_COMPILE_COMPLETE"
