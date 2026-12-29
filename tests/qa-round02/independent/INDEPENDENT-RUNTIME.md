# Round 02 independent integrated candidate review

## Result and release boundary

Source-only candidate. No new signed APK, installation or in-place update was attempted. Keep the known previous version until actual upgrade, recovery and device enforcement have been verified. This is not a claim that the phone has migrated to ledger v3.

The independently pinned compiled inputs from the frozen Round 02 production snapshot were:

- JVM app.jar: `32f20ae4f598e1feade794f594e009e5b89c7924ff4b66b1b48292b2a28b910d`.
- Linked resources APK: `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`; matches the preceding signed .2 build's resource bytes. Production source files were rechecked against the frozen snapshot.

All tests used isolated Robolectric 4.15.1 Android framework simulation for API 30 and API 35, native SQLite fixtures, native graphics mode where specified, and synthetic study/permission/browser inputs. No account or retail-app data, handset state, Internet permission changes, operating-system bypasses, real Accessibility grant or device-admin actions were involved. API-level JVM tests do not demonstrate actual OEM behavior.

| Independent pass | API 30 | API 35 |
|---|---:|---:|
| Established Activity navigation and SQLite flow checkpoints | 22/22 | 22/22 |
| Future-schema and saved-rule/no-grant negative controls (separate JUnit tests) | 2/2 | 2/2 |
| Compact planned-vs-logged Insights + empty-state checkpoints | 11/11 | 11/11 |
| Independently rerun ledger migration, rollback and retention harness | 89/89 | 89/89 |
| Actual UsageReader over mocked framework source, generation and retry checks | 21/21 | 21/21 |
| Synthetic browser AccessibilityNodeInfo/span controls | 10/10 | 10/10 |

Counts are asserted checkpoints in shared fixtures, not independent phone trials. Ledger harness: six JUnit scenarios per API, 12 total, all passed. Framework usage and browser suites: two JUnit scenarios per API per suite, four each, all passed. Established UI and new compact/empty checks used five isolated Activity scenarios per API.

## What passed
- Prior Calm Today design retains one unambiguous Start/Resume/Open action. A saved alternate timer plan, pause/recreation/resume and actual single stored journal entry survived the scripted sequence. Planner suggestion and hide/enable UI still work. No granted service is needed for timer controls, and diagnostics stays reachable.
- Safe future-schema test was updated to version 4 because the candidate now recognizes v3. Unknown newer DB was preserved, did not resemble an idle timer, and exposed recovery instead of Start. A configured rule with unavailable permission did not assert active blocking.
- A synthetic day with overlapping planned intervals and a 20-minute previous-day spill showed **Plan 1h 20m · Logged 25 min**. A separate 10-minute previous-date journal row was not included in today's logged value. The row named its date, counted overlaps once and stated logging by finish date rather than attendance. Plan link opened Plan with the current Exams/Weekly subtab preserved; Weekly remained reachable. Navigation did not start a timer, edit a slot or mutate history. Empty fixture showed real zero values, no saved sessions, no invented exam or active timer.
- Native SQLite v1→v3 and v2→v3 migrations preserved fixture planner IDs, Unicode names/dates/time fields and live and historical journal rows. v2 full fixture contains 50 plans and 50 weekly rows plus a running countdown and historical entries. V1 adds an empty weekly table rather than fabricating content. Deliberate migration table-name collision failed atomically; legacy schema, records and injected table survived and successful retry followed removal of the fixture-only collision. Post-deletion IDs and post-reset allocations were checked; stale edits rejected. Unsupported higher schemas were not downgraded. Old records with uncertain retention anchors remained preserved; exports excluded live session, private preferences and application-protection data.
- Synthetic OS event data passed actual UsageReader logic including unavailable grant, locked user, another-app-only history, lone selected pause (unknown rather than zero), a known 15-second target interval and revocation. Actual GuardUsageState allowed only one later qualified retry for an unknown sample, no retry while in-flight or from worker/timer callbacks, ignored stale result, invalidated on changed midnight and access loss, and saturated without overflow.
- Actual classifier continued to pass separately constructed Android framework nodes/spans for valid committed test address vs address-like query text, focus/edit, malformed Firefox emphasis, path-only mentions, page-body mimicry and duplicate candidate labels. No retail compatibility inferred.
- No unresolved regression in these completed independent scopes. Two initial harness assumptions were corrected, not silently ignored: the Plan-link assertion had initially required opening Weekly directly though the specified action opens the existing Plan tab; a Robolectric wall-clock setup could not force `java.time` to an arbitrary synthetic noon, so the usage fixture uses the actual local civil day during an isolated simulated framework run instead. Both corrected fixtures reran on both APIs with all assertions passing. No production change was needed for these harness corrections.

## Explicitly pending
- Install actual signed successor and its same-package/same-signer actual Android upgrade from .2. Verify recovery/export preparation and migration on expendable test data first. An old build reading a newer ledger schema is not a verified rollback mechanism.
- True Vivo Y28 5G Android 15 Accessibility and UsageStats service delivery, blocked-vs-unblocked target, opt-in/revoke, live foreground transitions, current social app UI selectivity, lock/reboot and timetable deadline enforcement remain unconfirmed.
- UI screenshots, test runs or simulated events do not measure physical battery usage, thermal behavior, Android OEM process management or all accessibility states. No percentage improvement or production readiness claim.

## Reproduction
The adjacent `replay` sources contain the established Flow/Negative fixtures (test future version incremented to v4) and separate compact Insights and framework usage/browser fixtures. The `run.sh` validates exact candidate input hashes and runs API30/API35 in JVM mode using preinstalled JUnit4, Robolectric framework dependencies, pinned Kotlin and SDK35. Pass the listed absolute artifact/dependency environment variables; use a disposable temporary directory. The main Round 02 `LedgerQA.java`, frozen legacy SQL schemas and `run-native.sh` are maintained separately in the same QA round. Repeat that runner with the same compiled jar, resource manifest/configuration and both instrumented SDK bundles. No production signing key, installed app or user database is needed.
