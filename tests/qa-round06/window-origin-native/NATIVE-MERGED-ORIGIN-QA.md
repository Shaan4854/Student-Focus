# Exact merged Round06 Android-framework JVM proof/classifier regression
Input app.jar SHA256: 16cc892d87530b77538d65e52818810a99f2299f60e1bb95afc1e1413f3d2790.
Input resources.apk SHA256: 33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089.
Merged GuardService.kt SHA256: 09f36f380c1ad2c41d89e7460bd959e1ce98d3292ae8718f7ed0a13437d848c9.
All verified before and after the run; no release source changes.

Robolectric 4.15.1 with pinned offline Android 11/API30 and Android 15/API35 instrumented framework JARs; exact compiled private GuardService.proof and production GranularClassifier on Android framework shadow objects. Current target window ID is explicit; separate synthetic wrong origin records use ShadowAccessibilityWindowInfo.setId and ShadowAccessibilityNodeInfo.setAccessibilityWindowInfo. Fixture asserts exact getId/getWindowId and preserved root-copy origin before invoking proof. Earlier Round04 15 checks per API retained with explicit equal metadata; new 19 checks exercise origin, diagnostics, whole-app and selective proof, false-root, mismatched child, hidden and foreign/null positive controls, browser/creator/Home/pillarbox cases. Distinct 34 verified checkpoint assertions per API (68 across two APIs); 2 JUnit test methods passed each API (4 total). Exact logs included.

The WindowInfo/Node/Rect inputs are synthetic; no active accessibility service bind, no live third-party screen, no actual overlay attachment, no phone or signed APK or battery test. Native Android framework JVM simulation exercises compiled code; not production device QA, not evidence of real Vivo error cause. The fixture sets a historical probe only for checking positive/negative reason semantics, not enforcement.

Reproduce `bash run.sh 30 35` in original sibling workspace layout. Runner fails on differing exact app.jar/resource digests. Generated classes and SDK dependencies are not bundled.

For the checked-in replay runner, provide `FOCUS_QA_COMPILE_DIR` (the matching internal compile directory), `FOCUS_TOOLCHAIN` (pinned SDK/Kotlin), `FOCUS_ROBO_QA_HOME` (Robolectric 4.15.1 dependencies in deps/ and simulated SDK jars in android/), and `FOCUS_QA_OUTPUT_DIR` (new absolute directory). Run `bash tests/qa-round06/window-origin-native/run.sh 30 35`. The adapted directory-parameterized runner was replayed against the exact compiled API30 inputs and both JUnit methods passed. Its artifact hash assertions require the recorded exact JAR/resource pair; when rebuilding, byte hashes must be independently confirmed before comparing results.
