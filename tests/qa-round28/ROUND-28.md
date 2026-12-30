# Pomodoro after a cold reopen

A student's two-round timer should restore the same session, not a new one. Losing Accessibility permission must not stop the study clock, and the app must not imply that rules are still running. A finished session should appear in History exactly once, without charging for a break or pause.

## What ran

A fresh compile of the Calm variant from the Round 27 production source, with Robolectric Android 11 (API 30) and Android 15 (API 35), English resources, and native SQLite. **Every stage runs in a separate JVM.** Each reader opens an isolated copy of a quiescent SQLite file from a previous writer. It does not regenerate history via SQL, call the app's recovery internals, or reuse the writer's singleton. Before opening the Activity, the harness sets the modeled boot count, monotonic age and optional-permission selection. Ordinary opt-in preferences are seeded anew; the repeat-plan preferences intentionally are not.

| Stage | User-visible check |
|---|---|
| Write the starting state | Tap Today → Start session (two one-minute work rounds, one-minute break). The Focus screen says “Awaiting connection” with Accessibility selected but not connected. Background at about 15 seconds. |
| Reopen within the break | At 85 elapsed seconds on the same boot, tap Today → Open session. See REST, round 1/2, and “Protection · Permission off”. The session ID is unchanged and earned work is exactly 60 seconds. Pause during rest, advance 123.4 seconds, and resume. Work round 2 starts, protection still reads off, and the final receipt and History both show exactly 02:00, Completed. |
| Reopen after the timer expired | At 260 seconds on the same boot, after the entire 180-second plan has elapsed, History shows one Completed row for the original ID and exactly 120 seconds of work. The extra 80 seconds, break and UI setup are not credited. |
| Reopen the archived state again | Load the post-completion ledger from the previous JVM. There is still only one matching row, no live timer, and the same History text. |
| Reopen on a different boot | Load the original checkpoint with a new boot count. History shows one Interrupted row, same ID; earned work matches the writer's durable lifecycle checkpoint, not the three-minute plan. |

The last four rows are recovery checks; the first is a setup and presentation control. See [per-stage results](matched-results.txt). Retained nine distinct Round 15 timer/reboot checks per SDK. Neither the count of JVMs nor the number of assertions represents feature coverage or physical-device reliability.

## What this does not prove

The two OS versions are simulated, not phone installs. Screen visibility and focus are delivered by the fixture: the paused Robolectric looper alone does not simulate a visible compositor. A first fixture omitted the visibility callback after the Resume button replaced the Focus view; the visible ticker correctly did not run. The final harness supplies a visible window before observing the live phase transition. That test-harness adjustment is not a production fix. A quiescent WAL checkpoint and a new JVM prove disk rehydration, not a kernel kill during a write or loss of hardware power. The fixture uses its own throwaway ledger only, not Android backup/restore. Permission states are injected into the isolated Android framework; no service bind, Settings tap or retail-app enforcement is claimed. No Vivo, low-memory killer, battery or timing benchmarks. No production edit, signing or installation.

## Reproduce

Use Linux, the pinned Android/Kotlin toolchain and offline Robolectric dependencies described in the preceding rounds. Compile with `FOCUS_TOOLCHAIN=/absolute/toolchain bash tools/compile-only.sh /absolute/new-compiled-dir`. Export that same `FOCUS_TOOLCHAIN`, `FOCUS_QA_COMPILE_DIR` (newly compiled directory), `FOCUS_ROBO_QA_HOME` (deps and android subdirectories), and `FOCUS_QA_OUTPUT_DIR` (new absolute results directory). Run `bash tests/qa-round28/run-framework.sh`. Run Round 15's framework script with a different fresh output directory for the retained suite.

The base is commit 607995964975e3cd5f61638579c2f914cfdb5f53, source ZIP SHA-256 70c1ea60def19a05a5f785be1fd4e0c98834f31b648350250ea9e536c0d65608. The rebuilt unsigned APK matched the preceding candidate byte-for-byte by SHA-256: 196a6cca440eaa71da6ccf43ad72aef3be55c11c4b757f5da51b9070c0e9b7c5. Package checks, archive integrity and alignment passed. To roll back, omit the new QA directory; no app data or release changes are involved.
