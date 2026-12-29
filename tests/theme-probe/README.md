# Student Focus Lab native theme QA fixture (independent, test-only)
This Android instrumentation package (org.focusqa.themeprobe) clicks visible native controls, captures actual UI, checks selected theme + Midnight after app force-stop/relaunch, then restores Daylight. It does not read Student Focus preferences/files, require its signing key, alter its code, or interact with real retail apps. It is intentionally separate from production. Tested on disposable AOSP API30 with exact 0.4.3 base APK.

Do not run on a primary/personal/managed phone. It force-stops the lab target, changes theme selection and launches the activity during tests. Use a disposable AVD with only synthetic test data, no active Accessibility or Device Admin grants. Build using JDK 17 and Android SDK 35 android.jar and build-tools 35.0.0; local Python3+Pillow and Dejavu font for capture audit.

    FOCUS_TOOLCHAIN=/path/to/pinned-toolchain bash build.sh
    # alternatively ANDROID_SDK_ROOT=/path/to/android-sdk bash build.sh

Build emits test-only theme-probe.apk, signed with fresh local disposable key; the build deletes that temporary key. Rebuilding later yields a different fixture signer, so remove only **org.focusqa.themeprobe** on the disposable AVD before reinstalling the rebuilt fixture; do not remove Student Focus or clear its data.

On the disposable, verify installed Student Focus APK (package com.shaanguard.studyfocus.hardened.lab) sha256 equals a4f8298c0c6fbd0ce72aa3393d6f666b73169e9476aeea1d450490e78d7284f7. Navigate away from any active timer, check Accessibility is off. Set ADB serial to the disposable emulator:

    adb -s emulator-5562 install -t theme-probe.apk
    FOCUS_QA_DISPOSABLE=YES ADB_SERIAL=emulator-5562 bash run-on-disposable.sh ./evidence-043
    python3 verify-captures.py ./evidence-043

The runner checks each native report, pulls screenshots from the **test fixture's own** debug files and copies selected accessibility trees. It does not claim all screen sizes/Android versions, Focus/Rules/Insights interactions in every visual theme, physical hardware, or battery. Each theme was a separate instrumentation invocation, six pass outcomes and 12 actual Today captures. Any missing label, unusual background, unavailable bitmap, unexpected package, or persistence failure is nonpass and needs inspection. Do not replace evidence with source previews or assign an automatic pass.

Actual native output includes a synthetic demo study history/count/rule prepared in prior QA, no user data.

The published portable runner adds QEMU/debuggable OS preflight checks. These wrapper checks are syntax-checked and were not exercised on the shut-down VM; the native Java test was exercised as described.
