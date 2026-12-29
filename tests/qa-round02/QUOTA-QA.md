# Round 02 | Daily usage limits and schedules

## Findings and scoped changes

Three independently reproducible defects in the prior candidate:

1. A usage query containing only unrelated apps could establish a fabricated zero for the configured target. So could a lone target PAUSED or STOPPED event with no reconstructed foreground interval. The reader now requires a same-day target RESUMED event to accept zero; positive reconstructed durations remain estimates. Mixed-app totals and genuinely queried zero remain valid. The all-app Insights aggregate is preserved.
2. A first unavailable usage query prevented any subsequent query until foreground proof was discarded. The candidate permits exactly one more read after an unavailable reply, on a later relevant target-entry, selective or focused-window signal with actual foreground proof, at least 500 ms after the reply. Title-only/foreign state churn and the worker's own callback cannot spend that retry. Pending or known samples are not reread; a second unavailable sample remains unavailable. No automatic retry timer or polling.
3. The cache keyed only to the local date. The new key includes the local midnight instant, so a same-date time-zone shift invalidates evidence on the next evaluation even if the settings broadcast has not yet arrived. Every invalidation and retry uses a fresh generation. Revoked access, stale/duplicate replies, screen-off and lost foreground proof cannot reuse a previous interval's cached estimate.

No manifest, permission, database schema, network, recovery control or enforcement priority changed. The once-only retry favors honest under-enforcement when Android has not supplied evidence over manufacturing usage.

## Reproducible evidence

All below are host tests, not a Vivo handset, real Android service lifecycle or retail-app acceptance test.

| Test on exact source | Previous candidate | Revised candidate |
|---|---:|---:|
| Extracted production UsageReader and actual UsageAccumulator; synthetic events/API branches (28 and 35), unlocked-user and AppOps stubs, fixed clock | 22/30 | 30/30 |
| Extracted private usage and pause paths; actual GuardUsageState; queued worker and clock stubs | 12/17 | 17/17 |
| Extracted production event routing; synthetic existing proof outcomes | 39/40 | 40/40 |
| Production guard-decision contracts; API35 compile stubs, JVM policy logic | 81 existing checks | 92 checks |
| Additional schedule oracle: four overlapping modes, DST transition windows, skipped civil date, 6 zone rule sets | Not previously run | 388 assertions |
| Python source-level wiring and invariants | Existing suite | 90 passed; one optional test skipped |

Reader test verifies peer-only events, lone target pause/stop, legitimate zero, first-use resume, separate package totals, pre-midnight activity, screen-off/reopen, missing access, locked user, exceptions and empty/null result. Cache tests include one bounded follow-up, repeated/late replies, known zero preservation, revocation during a pending reply, fresh grant, monotonic growth and day/zone changes.

Reproduce with the pinned Kotlin CLI jars and API-35 android.jar:
- `python3 tests/guard-retry/usage-evidence.py --kotlin "$KOTLIN_CLI_JARS"`
- `python3 tests/repro-usage-lifecycle.py --kotlin "$KOTLIN_CLI_JARS"`
- `python3 tests/repro-event-routing.py app/src/main/java/com/shaanguard/studyfocus/GuardService.kt --kotlin "$KOTLIN_CLI_JARS"`
- `ANDROID_JAR=/path/to/android-35/android.jar sh tests/run-guard-tests.sh`
- `tests/guard-retry/run-quota-schedule.sh`
- `python3 -m unittest discover -s tests -p 'test_*.py'`

The routing fixture checks dispatch logic through a deliberately synthetic focused-window predicate, not the platform's activity manager. Kotlin/API stubs establish compilation and policy behavior, not real event delivery. Preserve previous exact-candidate QA and rerun after integrating other patches and after signing.

## Physical-phone acceptance next

Use a harmless designated target, not system/phone/launcher apps. Keep normal Android recovery controls enabled. First establish ordinary whole-app enforcement using the existing pilot, then disable that control. In the exact installed candidate:

1. With voluntary Accessibility and Usage Access granted, enable a one-minute all-day LIMIT on the target. Record current app/version, local date/zone and initial usage estimate before launch. Start with a target and day with little or no known prior usage. Check below-threshold availability and eventual interruption, but distinguish today's accumulated usage from time spent in just this entry.
2. Repeat with Usage Access unavailable/revoked mid-use. The quota must not invent an interruption from old evidence; system recovery and non-usage rules retain their existing behavior. Restore voluntary grant and reopen target to check a fresh query.
3. Alternate target/other app, screen lock/wake, pause/recovery and normal reopen. Check that unknown/unobserved intervals never count as continuous proven foreground. Test no-lock screen wake separately, verifying which window/user-present events Android delivered by observable behavior, not private screen logs. Do not change the user's normal lock setup merely to test.
4. Isolate schedules before combining with limits. Include non-focus rule, focus-only work vs break/paused, end-exclusive time, overnight chosen starting day, local midnight and two overlapping rules. Inspect both sides of each boundary; the service's existing deadline path should re-evaluate actual live conditions. Manual clock/zone changes and deep sleep are separate lab cases, not reasons to force system settings on a personal handset.
5. Restore the original rules and permissions. Report only build, target/version, isolated rule, observed interruption and status, not private activity histories or accessibility data.

## Remaining real limits

- Android UsageStatsManager may return null until credential unlock and retains event history only for a limited period; OEM delivery can be late, incomplete or absent. A 6-hour pre-midnight seed can miss older open activities. Public events are not a continuously authoritative screen-time meter; same-class multi-instance activity, reordered timestamps and missing lifecycle transitions can under/over-estimate duration. A confirmed zero is an estimate from a valid target resume's reconstructed history, not proof that no OEM records were lost.
- Usage Access alone is not a grant to block; it does not guarantee that the other app emitted events for its current activity. The one retry cannot help if there is no later qualifying live event, or if both OS reads remain unknown. A separate full re-entry requests fresh evidence. No background polling, extra permission or persistence workaround added.
- The service's live proof excludes uncertain foreground, PiP, split screen, keyguard and system surfaces. Schedule/usage deadlines are event-driven while a window is proven. Android Handler delays can extend through deep sleep; normal screen-off and subsequent unlock/window signals invalidate and replenish state. If Android/OEM emits neither a qualifying return event nor user-present signal, no claim of enforcement is warranted. Forced-stop/revoked-service operation is not supported.
- Existing schedule predicates include local weekday and DST handling; schedule correctness in host tests does not prove callback delivery/timing on the user’s Vivo. No physical-device, retail-app or battery improvement has been established here.

Platform references: [UsageStatsManager](https://developer.android.com/reference/android/app/usage/UsageStatsManager), [UsageEvents.Event](https://developer.android.com/reference/android/app/usage/UsageEvents.Event), [Handler](https://developer.android.com/reference/android/os/Handler), [Intent](https://developer.android.com/reference/android/content/Intent).
