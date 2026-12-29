# Round 03 audio QA — recovered checkpoint

Production patches and both Java tests/runners are byte-for-byte recovered from the earlier independently validated round before a cloud reset. Their SHA-256 values below were checked against the prior observed fingerprints. This is a historical evidence checkpoint, not a newly performed native run of the merged candidate.

## Problems and fixes
- A paused Activity could still appear attached, shown, window-visible and focused before the OS separately updated its window-focus state. Direct actual MainActivity/FocusAudioRoom/FocusAudioPlayer shadow-Android tests observed an old queued Play grant a fresh focus request even though onPause correctly released the previous one. The fix requires MainActivity's existing resumed state as well as all existing window checks. Existing audio stop callbacks, focus-abandon order, no-autoplay gate and cancellation generations remain unchanged.
- Old/hidden SeekBars could overwrite the current preference with stale callbacks, including after collapse interrupted a volume gesture. The fix flushes a pending eligible volume drag on collapse, rejects user progress or drag-start from an ineligible room/hidden/detached bar, and uses the final native bar value only if still eligible. Hidden callbacks cannot alter gain or persisted preference. No new permissions, network, service, audio, timer-state or DND coupling.

## Previous observed evidence
Earlier exact unsigned compiled base jar SHA256 32f20ae4f598e1feade794f594e009e5b89c7924ff4b66b1b48292b2a28b910d; linked resources SHA256 33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089. Isolated patched class overlay SHA256 6fb62d17ac3346edf5e7c0956fd7548fc2c3166f6e00130146daa46be850d41b. This was not a signed APK. Original source commit d1b4e98052f487a3a84862456f1e14e5e8e1f212.

| Per simulated API (30 and 35) | Baseline | Patched |
|---|---:|---:|
| Player generations/async prepare/error/audio focus | 15/15 | 15/15 |
| Activity pause before window loss / return / detach | 11/13 | 13/13 |
| Focus page actual timer/sound interaction controls | 16/16 | 16/16 |
| Slider collapse/stale/retention + linked offline WAV header checks | 8/11 | 11/11 |
| Activity theme recreation, stop/destroy | 7/7 | 7/7 |
| Total per API | 57/62 | 62/62 |

Previous unchanged pure policy suite 2,185/2,185 and strengthened static + real source PCM checks 5/5. Actual FocusPages controls verified exact two-minute work time archived on Pomodoro completion; audio stopped on pause/exit/rebuild/finish, did not autoplay, and explicitly played ambient continued during an unchanged visible break. Tests use production Android Activity/framework class paths via Robolectric, shadow MediaPlayer events (not audible output), Native SQLite for ledger, and actual linked file descriptor headers. Synthetic visibility proof sets Robolectric's platform window flag; does not override application eligibility. Java21 requires opening java.io to Robolectric because its ParcelFileDescriptor interceptor uses reflection. No physical Vivo test, battery claim, or actual phone installation.

## Verified recovered fingerprints
eaab4e4a340f49fe9cedbdd48b1f0e09cab0d1d0056a073f123b736647934010 resumed-audio.patch
9151f93b2d7f6b96bb690755a5fce5bffa1225547d398e00659d72b6d5311bf7 slider-scope.patch
41e6b1609847fe1f2e291b76f094726d67dc235229682835c1e598a4a7197011 AudioLifecycleQA.java
dc01bf5ab3d14852d183b0f2f2bbdf9a0c791d43262f27b81d7f3df2ee409a70 AudioPageQA.java
7007177fee38fd8324222f200a3ac9867bc4ab142a1a7a3df26fe74ff9d8cb08 run.sh
a5e85655f04426da1bfdd9f31258f3b67df6d467f8dbfca76f0cbc68b29044d1 run-page.sh

Earlier directly validated isolated staged source SHA256 FocusAudio.kt ca38fc0d0da9728cb3e58b66667b4a9a913cead19d4fbc1f2ba4018aa3d7a73e; FocusPages.kt cb968db9528dc7343fa44a25d8e99c0eaf736ef7a66a83d9e90956c0d185d1f3; MainActivity.kt fdf406b9142bdc5c13af57b320946a9ffb9a33becc8affdf8c90bcef500f157a. MainActivity hash may change after merging other independent patches; do not treat old whole-file hash as merged candidate. Source-only patches recovered exactly and must be compiled and retested in final combined candidate before publication.

## Reproduction
Place test Java and shell files together. Configure QA_DEPS (Robolectric 4.15.1/JUnit transitive jar directory), ROBOSDK (instrumented SDK 30 and 35), PLATFORM_JAR (exact final compiled app), ANDROID_JAR (SDK35), KLIB (Kotlin stdlib), PROPS (matching Android build test_config.properties for manifest/resources/assets/resource APK). Run run.sh and run-page.sh. Apply patches only to the approved base/merge, review any context changes. Physical tests still required: audible sound and interruptions on Android15 Vivo, actual lock/background/call/notification shade, route changes and energy; no audio service or autoplay to silently compensate.
