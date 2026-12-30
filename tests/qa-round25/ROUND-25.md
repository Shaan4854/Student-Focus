# Student Focus: round 25 · Respect a late update-check opt-out

**Finding:** In the two network-enabled install tracks, an automatic release suggestion could still appear **after** the user had successfully turned automatic checks off. This was a late UI delivery, not an unauthorized APK installation. The offline Calm Preview has no update controls and its manifest requests no internet permission. This change does not enable an updater in it or fix social-app enforcement on a Vivo.

**Matched result:** R24 passed 72 of 80 updater journeys; this candidate passed 80 of 80. The only failing journey on R24 was pending opt-out: reproduced in **all eight** combinations of track (Original/Themes), framework (Android 11/API 30, Android 15/API 35), and locale qualifier (en-US/hi-IN). These are ten scenarios repeated under eight conditions, not 80 distinct defects or physical-device tests. Two additional offline Calm Preview controls passed on API 30/35. See [matched results](matched-results.txt).

## Reproduction and fix

1. In Settings, turn on optional automatic checks and explicitly confirm. Reopen the app so it starts a check. The test holds a matching published-release response.
2. Queue the user's tap to turn checks off on the real app's main looper; finish and join the real release-check worker before draining the two queued actions. The tap runs first and the saved setting is demonstrably off.
3. Before: the worker had already read the old setting. The app showed an automatic update dialog anyway. After: the app reads the saved automatic-check choice **inside the main-thread result delivery**. No dialog appears and no browser opens. Manual requests still work with automatic checks disabled.

Only production change: the final callback block of UpdateChecker.kt. Network-consent checks before the request remain in place. This suppresses a recommendation, not an already-sent request. No new capability, polling, storage, permission, signing key, remote endpoint or network request was added. A generation counter or worker cancellation would be more complex, would not reverse a completed request, and is not needed for this confirmed case. No migration or rollback data operation is required. Reverting that block to R24 restores the previous behavior.

## What was exercised

Real product MainActivity/Settings switch, standard confirmation dialogs, SharedPreferences, update worker, release JSON parser, main queue, and recorded external Activity intent under Robolectric. A test-only HTTPS transport supplies synthetic public-release metadata/status in each test JVM. The server, certificates, browser and installer are not contacted or launched. Network policy and installed identity come from separately staged product manifests/classes/resources, not an override of the production package name.

| User action / condition | Expected behavior observed on candidate |
|---|---|
| Leave default off; cancel consent; reopen | No request |
| Manually check while opted out; pick Later | Matching suggestion; no browser |
| Manually choose Open release | One browsable ACTION_VIEW for the canonical tag page, not an APK installer |
| Disable after worker finishes but before result is delivered | Saved choice wins, no suggestion |
| Disable while fetch still in flight | No suggestion |
| Reopen again inside the daily automatic-check window | No second request |
| Finish/destroy the Activity during a manual check | No late dialog or browser |
| Auto 503, then manual 503 and manual valid retry | Automatic failure quiet, explicit error visible, retry recovers |
| Listing contains an asset only for the other install track | Explicit error, no browser |
| Background app during automatic check; return | No interruption, no duplicate request |
| Offline Calm Preview with stale opted-in preference | No check controls, INTERNET permission or attempt timestamp |

The historical update suites also passed on both revisions: 91 release-parser/opt-in assertions and 38 update-protocol checks. Candidate independent protection/guard suites: 1,062 and 92 assertions. Python suite: 103 passed, 11 skipped, plus 198 nested subtests. Ten skips need the historical exact 0.4.3 source archive in the current workspace. The other optional strict guard-theme comparator was run separately with the actual R24 archive: all six tests passed (overlapping checks; not added to totals). Not all earlier project QA was rerun.

Calm baseline and candidate passed compile, package permission/component inspection, ZIP alignment and archive CRC checks. Internal **unsigned** Calm assembly SHA-256: R24 7e4edf5d61de9b4eaa67521f64823f6cb46cf60921e643e811fa004d8047940c; R25 196a6cca440eaa71da6ccf43ad72aef3be55c11c4b757f5da51b9070c0e9b7c5. DEX changed with the included shared class; exact resources.apk SHA-256 identical, 33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089. Original/Themes used unsigned host-test inputs, not signed distribution APKs.

## Replay and limits

Start from parent b0e5a295d59c9d97cbb6224cd8c9896ab42b7ef8, tree bdd9cae95eab06cea5d4056f53b77c5553ae2af8. Use the repo's pinned JDK/Kotlin 2.1.20, SDK 35 build tools, and offline Robolectric dependencies (4.15.1 API 30/35). Set FOCUS_TOOLCHAIN and FOCUS_ROBO_QA_HOME as for the other framework QA rounds. From this repo run:

    bash tests/qa-round25/build-track-inputs.sh original /absolute/fresh/original
    FOCUS_QA_COMPILE_DIR=/absolute/fresh/original FOCUS_QA_OUTPUT_DIR=/absolute/fresh/results-original-en FOCUS_QA_LOCALE=en-rUS bash tests/qa-round25/run-framework.sh

Repeat for themes and hi-rIN, each run with fresh output paths. For the offline negative suite compile the standard Calm source via tools/compile-only.sh and pass its output as FOCUS_QA_COMPILE_DIR. For the baseline, build old production sources and run **the candidate test suite** against those inputs. Matched results are derived from each completed JUnit run rather than a shell wrapper's overall exit code. A preliminary harness treated a CompoundButton's performClick return value as a gesture assertion; that return value does not prove a state change. The saved suite asserts the actual checked/persisted state and resulting UI. Four old outer baseline shell processes also emitted an EOF after completing their per-framework JUnit runs during runner editing; all eight baseline JUnit result files completed normally with precisely the expected single failing assertion. Final runner syntax checked; used unchanged across candidate runs.

No retail Vivo, actual network release, visible system browser, OS APK signature verification, physical power/latency, or handset upgrade/rollback tested. UI tests use English product strings in both locale configurations; not a translation review. The product opens a release **page** after an explicit action; it does not download/install APKs or establish a binary's signer in-app. No release, signing or remote modification was performed by this QA. Physical phone results remain pending.
