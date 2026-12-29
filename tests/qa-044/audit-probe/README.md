# Independent native layout audit fixture (test only)
The standalone instrumentation package org.focusqa.auditprobe has its own ephemeral signer. It observes/taps only the active Lab app (com.shaanguard.studyfocus.hardened.lab), actual visible native labels, screenshot and actionable node bounds. Host preflight uses the copied exact 0.4.3 safety implementation and requires actual QEMU debug/boot evidence, explicit candidate hash/version and installed APK hash. No access to target app database, user files, unrelated app windows or management settings. It does not install or erase the target app, grant privileges, or claim a human screen-reader test.
 
Run only on explicitly authorized sterile AOSP emulator, no personal data, active service or test admin. Build with JDK/SDK35:
 
    FOCUS_TOOLCHAIN=/path/to/pinned-toolchain bash build.sh
    # or ANDROID_SDK_ROOT=/path/to/sdk
    python3 test_capture_host.py
 
Fixture build compiles Java and signs with transient disposable key; generated key deleted. Do not publish compiled debug fixture unless explicitly required. Test APK installation requires -t; reinstall with a new ephemeral signer may require uninstalling ONLY this fixture on a sterile emulator; never clear target data. 

Create bounded plan.txt (semicolon-separated, no multiline labels):
 
    expect:Student Focus;capture:unique-name-today;tap:Rules;expect:Rules.;capture:unique-name-rules

Labels must match the actual current candidate UI and native tree; no guessed coordinates. Tap, editable text, and burst:Start 25 min (three actual native touch attempts at verified current button center; recorded elapsed device ms) require explicit --allow-ui-actions; destructive labels are rejected. type:Subject=QA Algebra uses the actual visible native EditText action only, limited to bounded synthetic fixture values; no direct database read/write. scrollForward/scrollBackward are native scrolling actions; tapFind/expectFind permit a bounded actual scroll search for a visible native label (no blind coordinates). capture tags must be unique (no stale files). For candidate with matching installed exact version:
 
    python3 capture.py --serial emulator-5564 --fresh-disposable \
      --apk /path/to/verified-candidate.apk --apk-sha256 independently_expected_sha \
      --version-name 0.4.4 --version-code 10 --aapt2 /path/to/sdk/build-tools/35.0.0/aapt2 \
      --probe-apk audit-probe.apk --install-probe --plan-file plan.txt --allow-ui-actions \
      --launch today --font-scale 1.0 --animation-scale 1 --allow-display-change --out ./capture-new-folder
 
Specify real expected version/code rather than assumed example. --font-scale 2.0 and --animation-scale 0 are separate explicit disposable functional/readability profiles; settings restored and recorded. API30 large text is linear old-platform layout, not modern nonlinear Android 14+/API34 200% proof. Match baseline/candidate 1x animation and actual display settings for motion comparisons. No idle screen/power/jank metrics from contact sheet alone.

Each capture yields actual device  PNG, JSON with candidate native UI tree, bounds, visible/enabled/clickable/editable actions, fixture configuration/density and true screenshot size; the runner records actual identity, system settings, fixture hash and restoration. A passing capture plan is not accessibility or runtime-feature proof. Only fixture-owned debug evidence is pulled; no target files read.
 
    python3 screen-target-audit.py ./capture-new-folder > manual-target-checks.json
 
Potential undersized bounds are flags for manual review (scroll clipping, parent hit area, TouchDelegate may enlarge actual touch targets). Inspect actual screen visual hierarchy/clipping/keyboard/scroll, color contrast, screen reader/TalkBack/Switch Access/one-handed usability separately. Do not claim accessibility pass from tree alone. 
