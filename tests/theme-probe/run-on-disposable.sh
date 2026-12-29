#!/bin/bash
set -euo pipefail
[[ "${FOCUS_QA_DISPOSABLE:-}" = YES ]] || { echo 'Explicit disposable-test confirmation required';exit 2; }
SER="${ADB_SERIAL:?Set ADB_SERIAL to disposable emulator serial}"
[[ "$SER" =~ ^emulator-[0-9]+$ ]] || { echo 'Only disposable AOSP emulator supported';exit 2; }
O="${1:?Pass an output folder}";mkdir -p "$O"
PKG=com.shaanguard.studyfocus.hardened.lab
FPKG=org.focusqa.themeprobe
EXPECTED=a4f8298c0c6fbd0ce72aa3393d6f666b73169e9476aeea1d450490e78d7284f7
A=(adb -s "$SER")
[[ "$("${A[@]}" shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ]]
[[ "$("${A[@]}" shell getprop ro.debuggable | tr -d '\r')" = 1 ]]

[[ "$("${A[@]}" shell getprop ro.build.version.sdk | tr -d '\r')" = 30 ]]
base="$("${A[@]}" shell pm path "$PKG" | tr -d '\r' | head -1 | sed s/package://)"
[[ "$("${A[@]}" shell sha256sum "$base" | cut -d' ' -f1)" = "$EXPECTED" ]]
[[ "$("${A[@]}" shell settings get secure enabled_accessibility_services | tr -d '\r')" = null ]]
if "${A[@]}" shell dumpsys device_policy | grep -F "$PKG/com.shaanguard.studyfocus.FocusAdminReceiver"; then echo 'Disable the test app admin on the disposable emulator first'; exit 2; fi
# Fixture must be installed separately, as instructed in README.
"${A[@]}" shell pm path "$FPKG"
for k in orbit paper koi signal after pop; do
  timeout 360 "${A[@]}" shell am instrument -w -e key "$k" "$FPKG/.ThemeProbe" | tee "$O/theme43-$k-instrument.txt"
  for suffix in day.png day.txt night.png night.txt persisted.txt; do
    "${A[@]}" exec-out run-as "$FPKG" cat "files/theme43-$k-$suffix" > "$O/theme43-$k-$suffix"
    test -s "$O/theme43-$k-$suffix"
  done
  grep -q "THEME_PASS=$k" "$O/theme43-$k-instrument.txt"
done
