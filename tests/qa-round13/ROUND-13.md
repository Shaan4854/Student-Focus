# Round 13: a planner left open across a change of date

**Source candidate, not a released APK.** Baseline: R12 commit `ccff5563f4f2efd34c678b507f0f2095edb95ad2`. All 453 source paths and their bytes from the supplied archive were checked against the baseline Git tree.

**Reproduction:** Put Physics on today's date and Maths on tomorrow's. Leave Plan → Exams open. After the calendar rolls over, Physics should show “Past exam”, Maths should show “Today”, and any suggested study block should now be Maths. R12 kept the old labels and old suggestion even though its existing receiver received the date event. Re-entering the tab worked. The old confirmation handler revalidated a recommendation before applying it; the defect is misleading displayed state, not corrupted study records.

**Fix:** Route date, clock and timezone notifications already received by the foreground Activity to the current exam pane. Compare local dates, then update the existing countdown text views; only replace the suggestion row if its underlying plan changed. Keep focus, scroll, open editors and in-progress input. Weekly view and unrelated tabs stop observing the exam view. Existing pause/resume registration and explicit revalidation at the point of use remain. No new timer, receiver, wakeup, background job, database query on date notification, schema, permission, analytics or network call. A platform that delays a date broadcast can delay a foreground label; returning to the page still rebuilds it. No change to blocking or to how actual sessions are counted.

**Decision:** Rebuilding the whole screen on a clock broadcast would detach controls underneath an open repair picker. Minute-by-minute updates are unnecessary for calendar dates. Reusing the foreground notification and the 50-plan-capped, already-read data gives in-place updates at a meaningful boundary. No claim of measured battery savings.

## Matched evidence

Actual compiled MainActivity, native views, planner data store, Android broadcast registration and button callbacks under Robolectric 4.15.1 with native SQLite. Same runner on API 30 and 35. The suite checked both en-US and hi-IN resource locales, asserting the active locale. R12 passed **2/6 per API and locale**; R13 **6/6 per API and locale** (8/24 versus 24/24 runs of the same six scenarios, not 24 features). The fixtures cover:

- A real change of the simulated calendar from 23:59 UTC to 00:01 UTC without changing zones, plus a later forward jump and reversal. Exact row identity, dates and suggestion eligibility checked.
- A zone transition Honolulu → Kolkata → Honolulu on the same simulated instant.
- Opt-out, updating a suggestion's rationale, and what happens when an old suggestion dialog is confirmed after the date changes.
- A half-written edit in an open dialog, subsequent cancel and unchanged saved subject.
- Weekly tab isolation, background/resume and duplicate same-date notifications.

The tests issue Android intents inside a disposable test JVM. A Linux test-only realtime-clock shim makes civil date changes repeatable; it does not change system settings, the host clock or monotonic time, and is not in the app. The JUnit runtime displayed during these tests is not a benchmark. Production assumption: normal OS delivery as in the existing Activity receiver. The test does not establish OEM broadcast timing.

Retained: 36/36 standing host groups (including Python: 113 passed, one optional prior-source comparison skipped and separately run against actual R12). Legacy planner recovery: 34/34 framework assertions per API. R12 quota: 231/231 host assertions and 5/5 targeted framework tests per API. Internal unsigned build went through Kotlin compilation, resource linking, D8, packaging and integrity checks. Evidence in the adjacent results files.

## Reproduce

Use the pinned Kotlin 2.1.20, Android 35 and R8 toolchain specified by `tools/bootstrap.py`. Run `bash tools/compile-only.sh /new/absolute/build` on R12 and R13 separately. For each build set `FOCUS_QA_COMPILE_DIR`, `FOCUS_TOOLCHAIN`, `FOCUS_ROBO_QA_HOME` (layout: `deps/*.jar`, instrumented 11 and 15 in `android/`), a new absolute `FOCUS_QA_OUTPUT_DIR`, and `FOCUS_QA_LOCALE=en-rUS` or `hi-rIN`. Run `bash tests/qa-round13/run-framework.sh` from the **R13** tree for both. The expected R12 result is non-zero. The toolchain layout and inherited host commands are documented in R12; the standing regression entry is `tests/qa-round07/run-host-reference.sh`.

**Limitations / rollback:** No installed candidate, real Vivo Android 15 clock-change test, OEM power/battery measurement or signed version upgrade. No diagnosis of retail-app selective blocking. On a physical pilot, compare Plan after normal local midnight or a legitimate zone change; verify the still-open edit is preserved and the next applicable exam suggested. Revert FocusPages.kt, MainActivity.kt and the adjusted dashboard source-contract test to R12 to roll back this source change. No stored-data change, uninstall or clearing app data required.
