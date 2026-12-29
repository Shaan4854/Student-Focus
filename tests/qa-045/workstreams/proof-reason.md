# Deferred diagnostic proposal (not included in 0.4.4)

## Goal and limits
User's vivo Y28 5G Android 15 app-blocking issue has **not been reproduced on the physical device** by this workstream. First use the existing signed 0.4.4 physical pilot and its separation of Android switch, service listing, connection and rule status. Only consider this optional test if the configured whole-app block still fails. It is not a fix, background monitor, capability expansion, or claim about Regain or vivo internals.

This isolated proposal is based on the frozen 0.4.4 merged sources. It contains no changes to the actual merged tree, signed APK, user data, release or repository. `sha256sum -c baseline-hashes.txt` verified the exact source files remain unchanged.

## Optional operation
Open Protection diagnostics → Start local test → close → open **one** ordinary configured app from Home while a simple enabled whole-app rule is due → return to Protection diagnostics and Refresh. Read the one reason (if any). Stop and clear test afterward. The permission and connection rows remain the authoritative availability evidence. A waiting test means no configured-entry sample was recorded, not proof that Android delivered zero events; selected/connected service status must be considered separately.

No proof is retained by default. Explicit Start creates one bounded local enum. While active it records a configured app's entry/active-root discovery outcome, or an actually attached interruption result. On return from the app to the diagnostics UI, prior-target window proof can legitimately fail because the target was left; those reproof rejections are excluded from entry sampling. This is **last test result**, not current protection. An actually attached intervention during the run may replace an earlier reason. No repeated scan, polling, scheduling, logs, content, recorded package names, target identity, timestamps, history, persistence or network. Clear on Stop, rule reload, consent/global protection changes, Usage Access change, connection/interrupt/current service stop, or process death. Clearing when a permission changes is intentional: restart the test under the new permission condition.

Potential messages include missing/uncertain Android windows, active system/keyboard/other accessibility overlay, focus/PiP/app count, unavailable root, package mismatch, unsafe app-only bounds, no due rule/matched condition, changed policy, interruption pending/attached/failed and safe evaluation failure. A structural failure must **remain fail open**. It does not license broadening eligibility, ignoring focused system surfaces, or turning off Android safeguards. Generic match failure deliberately does not classify why a selective filter is unknown.

## Changes and constraints
Only 3 production files in candidate: new GuardDiagnosticProbe.kt, diagnostic-only instrumentation in GuardService.kt, explicit Start/Stop section in existing MainActivity diagnostics. No manifest, permission grants, AppOps logic, window routing criteria, classification, rule activation, storage, updater or recovery changes. Normal overlay rendering, strict reflection and system/launcher recovery are preserved.

Instrument existing proof returns only; no extra calls to Android APIs. The earlier known false-negative routing fix remains exactly unchanged. Removing the local diagnostic reject helper/label and its parameter from the new proof body produces the exact old byte string. Ten compared safety/route/usage/recovery sections are otherwise byte identical. Actual proof predicates are exercised with synthetic Android inputs below. If integrating, regenerate only the **deliberately changed** method fingerprints in tests/theme_baseline_contract.json (reload, enter, proof, evaluate, stopInternal) after independent review; keep old frozen salts elsewhere. No claim that an old theme-only fingerprint will pass against intentionally altered source.

## Verified
- Pure **actual** GuardDiagnosticProbe: 64 assertions pass, default off, disabled recording, every enum, entry-only capture, stop/restart, departure preserving last result, pending vs attached, no history.
- Exact extracted real proof() and GuardEdges.candidate/sameWindow with deterministic synthetic Rect/Win/Node/Display stubs: 17 cases, 142 assertions pass; null window list, unexpected counts, >18 windows, foreign active overlay, unavailable foreign root, IME/system, focus/PiP, missing root, package mismatch, initial and final bounds, valid app and own/inactive overlay; returns identical decisions with diagnostics enabled, disabled and non-entry proof. Window recycling covered in each provided list. This **is not native Android compositor or OEM runtime validation**.
- Actual SDK API 35 guard decision suite: 81/81.
- Actual extracted event routing host fixture: 26/26 (production evaluate/proof modeled in that fixture, separate exact proof test above).
- Python static integration contracts: 6/6 probe, 14/14 guard, 5/5 authoritative protection status.
- All production Kotlin type-checks against pinned Android SDK 35 android.jar and Kotlin 2.1.20 with synthetic compile-time R constants. No Android runtime, APK signing, resource packaging or phone UI performed for this proposal.
- Patch dry run on baseline succeeds.
- Frozen SHA verification passes.

Not tested: actual physical app launches, real Android/vivo event ordering/permission suppression, runtime diagnostic UI on device, dynamic accessibility structures, battery impact, exact package build/signing/install. A physical reason screenshot would guide the next correction; do not claim feature parity.

## Reproduce
In candidate, using the pinned SDK/JVM tools already provisioned:
```sh
export KOTLIN_CLI_JARS=<project-toolchain>/kotlin
export ANDROID_JAR=<project-toolchain>/sdk/platforms/android-35/android.jar
sh tests/run-guard-probe-tests.sh
sh tests/run-guard-tests.sh
python tests/repro-guard-probe-proof.py --kotlin "$KOTLIN_CLI_JARS"
python tests/repro-event-routing.py app/src/main/java/com/shaanguard/studyfocus/GuardService.kt --kotlin "$KOTLIN_CLI_JARS"
python -m unittest discover -s tests -p 'test_guard_probe_wiring.py'
python -m unittest discover -s tests -p 'test_guard_wiring.py'
python -m unittest discover -s tests -p 'test_protection_status_wiring.py'
```
Run logs guard-results.txt, probe-results.txt, proof-results.txt, event-results.txt and typecheck-results.txt in proposal. R.kt is a synthetic local compile stub, **not an app source/delivery file**. Patch only selected changed source/tests, no tmp/build/log data. New run-guard-probe-tests.sh can be run with sh regardless executable bit. Source hashes and patch digest are separately inspectable.

## Decisions
- One reason enum rather than logcat, screen capture, exported debug state, persistent trace or identifiers: sufficient first differential diagnosis with less privacy and performance exposure.
- Explicit start/stop rather than automatic capture: consent and clear data boundary.
- Exclude prior-target leaving proof failures: captures useful result in diagnostics without mislabeling expected navigation departure, at the cost of not diagnosing later unrelated-window transitions.
- Diagnostic message distinct from live status and event counts: no implied enforcement or proof of event delivery. Existing state model remains authoritative.
- No attempted correction based merely on enum reason or vendor marketing; require reproducible evidence.
- No integration into signed 0.4.4. Start the real pilot with that stable baseline and only integrate in a new release if indicated. 

Integrated into successor 0.4.5 only after 0.4.4 froze and user reported physical blocking issue. Exact independent diff comparison, normalized proof equivalence and final checks are recorded separately. No empirical handset diagnosis or new enforcement capability.
