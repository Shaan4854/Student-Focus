# Keep observed timer work when Today is open at an unexpected restart

**Source candidate, not an installable update.** Verified all 466 tracked blobs and modes against the R14 source tree and checked the source archive SHA-256. The only app changes are the Today active-session display and its use of the existing timer checkpoint mechanism.

## What failed

Start a 25-minute session and return to Today. Once it shows 23 minutes remaining, power can be interrupted before Android delivers an Activity pause callback. R14 had updated the display but not the live database row. At the two-minute test boundary its saved elapsed amount was still zero. On a new boot the app correctly refuses to count unobserved time, leaving it without evidence for those minutes. On the same boot an ordinary process restart already recovers the full monotonic elapsed time. The full Focus screen already made visible checkpoints; this is not a general timer or journal failure.

## Decision

Use the minute/phase refresh that Today already schedules. Only while its Activity is resumed, its window focused, and the timer running, checkpoint if there has been at least another minute of provable study. No per-second write, new wakeup, background job, service, permission or database schema change. At a Pomodoro boundary the first observation after work ends can be in rest: preserve the earned work once; additional pure rest does not earn another checkpoint or add to study totals. The Focus screen's more frequent refresh and explicit phase checkpoints remain unchanged. Existing pause, complete, immediate recovery and same-boot monotonic logic still apply.

The trade-off is an additional foreground database write when enough work has accrued. Writing every second would cost more; deriving time from a wall-clock jump across a reboot would invent work. Time since the last successful checkpoint can still be lost. No claim of a fixed maximum loss or battery saving under OEM delays, storage errors or suspended UI.

## Matched tests

The test sets up a clean disposable ledger, taps Today → Start session, returns to Today and advances the Robolectric foreground looper. It reads the saved row with a separate read-only SQLite connection. For abrupt interruption it closes the cached database and clears the test process's cached store/boot identity, sets a new test boot count and reopens the real ledger without calling Activity.onPause first. This simulates a reboot boundary; it is not power loss or a reboot on a phone.

Nine cases: countdown with two displayed minutes; stopwatch with one displayed minute; a Pomodoro work→break transition excluding rest; repeated and sub-minute refreshes; background without new checkpoints; paused timer surviving a new boot without extra credit; window focus lost; same-boot cold reopen with an uncheckpointed fraction; natural completion exactly once. Same cases on Android 11/15 simulated frameworks and en-US/hi-IN resource locales. R14 passed 5/9 in each configuration. R15 passed 9/9 each (20/36 → 36/36 repeated cases, not 36 features). All 36 standing host test groups passed. Native SQLite is exercised under Robolectric, not a physical Android stack.

## Reproduce and rollback

Use the Kotlin 2.1.20/Android SDK 35/R8 tools in tools/bootstrap.py. Build R14 and R15 separately with tools/compile-only.sh into fresh absolute directories. Set FOCUS_TOOLCHAIN, FOCUS_QA_COMPILE_DIR, FOCUS_ROBO_QA_HOME (deps/*.jar and android/ instrumented libraries), a new absolute FOCUS_QA_OUTPUT_DIR, and FOCUS_QA_LOCALE=en-rUS or hi-rIN. Run bash tests/qa-round15/run-framework.sh from R15 against both compiled inputs. The baseline should return nonzero. Run tests/qa-round07/run-host-reference.sh for standing regressions. See adjacent results files.

Rollback: restore MainActivity.kt, SessionStore.kt and the matching source fingerprint in tests/theme_baseline_contract.json from R14. No migration or clearing local records. No signed upgrade, live phone reboot, measured disk latency, battery or OEM lifecycle test. This does not verify selective retail blocking.
