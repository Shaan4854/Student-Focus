# Round 27 | Does a scheduled block actually appear and let go?

**Scope:** Eight user-observable schedule journeys, on simulated Android 11 and 15. Tested against the unmodified production service built from R26. No production change or new installable build is proposed.

## What changed in the test

Existing calendar and midnight tests cover schedule math and usage-limit rollover; R26 covers switching app windows. The missing intersection was exercising the actual attached interruption panel when the same foreground app remains open through a scheduled time change. This fixture feeds two independent clocks, delivered Android broadcasts and simulated foreground metadata to the compiled service. A passing boolean from schedule math alone is not a pass: the test examines the resulting attached View, its removal, and where appropriate the persisted intervention counter.

| Scenario | Required observation |
|---|---|
| Wednesday 10:00–10:01; enter at 09:59:58 | No panel at 09:59:59. One attachment at 10:00:00, same View at 10:00:59, detached at 10:01:00, one journal entry. No further accessibility event. |
| Wall clock already 10:04 when the start callback is delivered | The callback consults current window proof. It does not briefly block the app or log an intervention for the expired interval. |
| Manually move the clock backward across start and then forward past end | TIME_SET releases the old panel, the recomputed deadline starts a new interruption, and the second change releases it immediately in the simulator. |
| Change from UTC to Kolkata and back while the same app is open | A 15:40–16:00 local rule switches on at 15:45 in India and off when returning to UTC. No second app-entry signal required. |
| Wednesday-only overnight rule, 23:00–00:02 | Screen-off detaches. Midnight and screen-on while locked do not read window proof. Unlock on Thursday at 00:01 restores the still-active Wednesday rule; it ends at 00:02. |
| Rule expires while screen is off | No additional window proof during the simulated sleep interval. Waking does not resurrect the block. |
| A different app occupies the screen when the rule begins | Old target metadata cannot block the unrelated app. A new entry into the actual target interrupts; its real Pause button releases and a clock-change broadcast does not undo the pause. |
| New York DST fall-back, Sunday, November 1, 2026, 01:00–01:30 | Both local occurrences of 01:00 interrupt separately. Both occurrences of 01:30 release. Two acknowledged interventions, no time-change broadcast or new app event needed. |

## Evidence and limits

- Baseline commit `433a8b9ff556c6f839688186069258ee9080d575`, 530 paths, tree `228a6d2d6f79fc29fd088933e75d05c4bd8b5f41`. Verified input ZIP SHA-256: `595880e46d4bf3c64ff8812c5834ff0ed44ef07d6131e79d391abcdfbddb246b`.
- Compiled the Calm source variant afresh with Android 35 tools/Kotlin 2.1.20. Package component/permission checks, archive integrity and alignment passed. Internal unsigned APK SHA-256 `196a6cca440eaa71da6ccf43ad72aef3be55c11c4b757f5da51b9070c0e9b7c5` matches R26. No signature or install.
- See [matched JUnit results](matched-results.txt). Eight distinct R27 journeys on API 30 and 35; nine existing R26 journeys on both. These are scenario executions, **not** device counts, correctness percentages, or a guarantee. The entire historical suite was not rerun.
- The foreground/window and keyguard state, broadcast delivery and timing were modeled; production rule persistence, evaluator, Handler callbacks, recovery buttons, actual View attachment, and native SQLite were exercised in Robolectric. The scheduled rule was seeded through the production save API; this is **not** a rule-editor UI test. The test-only C shim changes only the private test process's calendar. It does not set the host clock, modify the OS or ship in the app. Time advances in discrete steps; JUnit-reported runtime is not a benchmark and is deliberately omitted.
- No physical Vivo Y28 5G, real retail app, Doze, Android Settings clock change, OEM receiver latency, compositor, wall-clock delay frequency, energy or background survival were measured. An OS callback arriving late cannot enforce a block in the past. This round asserts correct state at delivery, not punctual delivery by Android.
- Manual next step if desired on the phone: configure a short schedule for one harmless app. In fullscreen, note whether it blocks/releases at the local times; repeat while locking through the end and then opening the app. Record app version, expected/observed times and diagnostic reason only. No need to change the actual phone clock, weaken settings or clear app data.

## Reproduce and roll back

Run `tools/compile-only.sh` with an unused absolute output directory and the pinned `FOCUS_TOOLCHAIN`. Set `FOCUS_QA_COMPILE_DIR` to that output, `FOCUS_ROBO_QA_HOME` to the offline Robolectric 4.15.1 dependencies plus API 30/35 instrumented jars, and `FOCUS_QA_OUTPUT_DIR` to a fresh absolute directory. Run `bash tests/qa-round27/run-framework.sh` on Linux/glibc with a C compiler, Python 3, and the JDK. Then run `tests/qa-round26/run-framework.sh` with a separate fresh output directory. R27 reuses R26's simulated accessibility-window fixture, not its tests. Rollback: omit the new tests/qa-round27 directory; there is no app or data migration.
