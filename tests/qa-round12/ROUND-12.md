# Round 12: restarting a daily limit at midnight

**Scope: an unsigned source candidate, not an APK update.** Exact parent R11 commit `37e1544b720452035bb2d16664ca99feb2440d9e`, Git tree `8c7a4ba6f07929491270dc6b05c7bc53e3136a9f`, 442 tracked paths. The source archive's SHA-256 was independently checked against `93f9e330b0622c1d786c6453f864edbdecb3e59d8b9fafe23f8257d4e9d1ebe8`; a reconstructed Git index matched the parent tree.

## Verified behavior

**Reproduction:** set a one-minute daily limit and keep the same app open, awake and fully focused across the change of day. Before midnight, yesterday's 2 minutes can legitimately trigger an interruption. If the existing calendar-boundary callback samples the usage stream **at exactly the first millisecond of the new local date**, its clipped history correctly totals zero. R11 drops all zero-duration rows and sees no new-day resume event (the app never left foreground). It reports “unknown,” releases yesterday's block, then arms the next midnight, not the one-minute limit. With no new input/window signal the guard misses the next interruption. A qualifying later foreground signal can request fresh evidence; the app is not necessarily unblocked all day. A sample 2 seconds after midnight already works in R11 with the same history. Device incidence and OS timing frequency are unknown.

**Correction:** explicitly distinguish a measurable zero from unavailable evidence at the instant of the new day. Only a package-specific query with a named, still-resumed activity, an interactive display and no visible keyguard can yield this new zero; a closing or device-restart record invalidates that activity. The existing six-hour pre-midnight lookback, permission gates, fresh current-window proof, elapsed-time quota tracker, next-deadline scheduling, and voluntary recovery remain unchanged. No additional query, timer, permission, service, persistence or network behavior was introduced. The all-app Insights reader still omits zero rows.

**Not inferred:** an empty/unavailable stream, missing class, history outside the lookback, only a different app, a closed/locked app, or loss of Usage Access do not become zero merely because the date changed. Missing Android lifecycle records can still make estimates incomplete. This does not establish why any particular retail-app or Shorts/Reels filter failed.

## Matched evidence

| Check | R11 | Candidate |
|---|---:|---:|
| Production reader + reducer + service evaluation and deadlines, with explicit synthetic platform ports | 189/231 assertions | 231/231 |
| Actual compiled `UsageReader.usedTodayMs`, simulated Android API 30 | 4/5 tests | 5/5 |
| Same compiled-entry test, simulated Android API 35 | 4/5 tests | 5/5 |

The host matrix calls the actual guard's event-routing, evaluator and usage-cache method bodies. Fixtures supply app-window proof, AppOps, persisted usage events, clocks, Handler and executor. The assertions are correlated checks, not 231 independent devices. It covers a previously exhausted day, zero at the reset, a deadline at exactly +60 seconds, no early block, no new user event or repeat query needed, voluntary departure, OS permission loss, screen-off, closed and unrelated windows, dynamic timezone change, a competing earlier schedule end, and the +2-second unaffected case. Time zones include UTC, India, a Santiago midnight DST gap and the historical Apia date-line change. API 28/30/35 in this matrix select synthetic code paths only.

The separate framework test calls the **unmodified compiled reader** through its public entry point with the appropriate Android query overload. Robolectric supplies permission, unlocked-user and usage-event data. A Linux process-local shim freezes only the test JVM calendar; monotonic time and the host clock are unchanged. It is not a physical clock change or a live Android service/overlay. See `matched-results.txt`, `framework-results.txt`, `compile-results.txt` and `regression-results.txt`.

## Reproduce

Use fresh output directories. Set `FOCUS_TOOLCHAIN` to the checksum-pinned toolchain restored by `tools/bootstrap.py`; set `JSON_JAR` to org.json 20240303. Run from candidate:

```sh
python3 tests/qa-round12/review-scope.py /path/to/exact-r11 .
python3 tests/qa-round12/repro-midnight.py /path/to/exact-r11 --kotlin "$FOCUS_TOOLCHAIN/kotlin"  # expected failure
python3 tests/qa-round12/repro-midnight.py . --kotlin "$FOCUS_TOOLCHAIN/kotlin"
bash tools/compile-only.sh /new/absolute/build
FOCUS_QA_OUTPUT_DIR=/new/absolute/host bash tests/qa-round07/run-host-reference.sh
FOCUS_QA_COMPILE_DIR=/new/absolute/build FOCUS_ROBO_QA_HOME=/path/to/robo \
  FOCUS_QA_OUTPUT_DIR=/new/absolute/framework bash tests/qa-round12/run-framework.sh
```

Use the same framework launcher with a compile of R11 for the expected baseline failure. Framework directory layout is documented in `../qa-round11/ROUND-11.md`. The historical Python matrix can additionally use the exact 0.4.3 QA archive via `FOCUS_QA_BASELINE_ZIP`. Kotlin 2.1.20, SDK/Build Tools 35, R8/D8 8.9.35, JUnit 4.13.2, Robolectric 4.15.1, 11/15 instrumented JARs. Platform references: [UsageStatsManager.queryEvents](https://developer.android.com/reference/android/app/usage/UsageStatsManager#queryEvents(long,%20long)), [UsageEvents.Event](https://developer.android.com/reference/android/app/usage/UsageEvents.Event).

**Not tested:** Vivo Y28 5G Android 15; OS-attached service on actual consumer apps across midnight, OEM process survival, clock jitter, performance and physical battery. No new emulator image, installation, signing key or release was used. On a consenting test handset, use a harmless selected app, an all-day one-minute rule and normal recovery; observe actual quota release/re-entry across local midnight and verify immediate Home/Settings access. A fast or late provider read is not proof of the exact timing-specific failure.

**Rollback:** revert the two source changes (`Core.kt`, `FocusStore.kt`) and their two matching theme-regression inventory hashes, or use the parent R11 branch. No database change, user-data deletion or reinstall is needed for source rollback.
