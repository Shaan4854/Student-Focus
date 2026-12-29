# ASTRA 5 — protection truth and diagnostics foundation
## Scope and baseline

Read the entire five-page Student Focus UX & Motion Research Plan PDF, all twelve sections of the ADVANCED DIRECTIVE, the frozen 0.4.3 Source-QA archive and its feature acceptance/Android native runtime evidence.

Frozen input SHA-256: **2d90c521b3e49c21c54f9fe493acb0fb901cb97b28dc24692a10b1355ffa0cff**.
The archive was extracted into this isolated proposal. Its SHA was checked and ZIP CRC validated. Neither the frozen archive nor shared worktrees were edited. No signing, device, retail-app access, GitHub actions or data migration was attempted here.

The exact earlier 0.4.3 Lab RC install (SHA a4f8298c0c6fbd0ce72aa3393d6f666b73169e9476aeea1d450490e78d7284f7) passed 12 completed Android 11 disposable-emulator runtime scenarios; its native evidence includes harmless app fixture overlay, Home recovery, stock Settings, Accessibility revocation, same-signer upgrade/readback, admin removal, timer and themes. This is baseline evidence only. Existing four selective retail layouts, actual Android usage-limit behavior on the user's device, API35 owned Quiet operation and physical battery remain unverified.

## Audit taxonomy

| Severity | Classification | Finding and evidence | Resolution |
|---|---|---|---|
| P0 | VERIFIED source + extracted production method | Baseline MainActivity.health() distinguishes consent, global enable, Accessibility permission and service connection, but returns the identical Connected label across no enabled rules, future schedule, usage access missing, loading, rule read failure and actual interruption. Baseline method replay demonstrates all seven situations print Connected. This is missing diagnostics, not proof that the old guard falsely blocked. | Add one central immutable state model; dashboard/rule/editor/diagnostics agents consume it rather than inferring from saved rules. |
| P0 | VERIFIED source | GuardService sets connected before asynchronous rule loading. Old loader collapses database read failure to emptyMap and exposes no failure signal. | Preserve exact loader fail-open enforcement, separately publish LOADING/FAILED/LOADED with the requested saved-rule revision. |
| P0 | VERIFIED source | Baseline no exposed currently attached intervention evidence. A successful addView attempt is not equivalent to an attached view, and schedules alone cannot prove a blocked screen. | Report a live intervention only through selected local rule id + actual view attachment, same current service/rule revision, confirmed requirements and current visible guard reference. |
| P0 | VERIFIED source | Diagnostic read of permission used boolean fallback false, conflating unknown Android permission evidence with explicit denial. | One Android tri-state query of existing enabled-service list; old boolean delegates to confirmed GRANTED. No new permissions. |
| P0 | VERIFIED existing QA | Existing stale usage cache, strict pause reflection, emergency/Home, role exclusion, clipboard/content privacy constraints have prior host and fixture evidence. | Preserve all decision methods, existing usage generation and classifier, store schema, manifests, permissions, admin and system UI. Diagnostics listeners are notified only after old overlay touch release; no new blocking behaviors. |
| P1 | INFERRED | Coarse status may create false user confidence or repeated troubleshooting. The actual user cognition was not measured. | Explicit copy: Ready to check vs Intervention shown; error/permission/experimental states distinguish next action. Usability testing pending. |
| P1 | UNTESTED | UI status under physical Android 15/OEM, actual event loss, power saver, low-end frame timing and battery. | Integration device validation required. No benchmark or reliability percentage asserted. |

See baseline-health.log / repro-baseline-health.py for extracted method replay. It proves the old method's representational limits, not the state of any real device.

## Production interface (stable for integrations)

`ProtectionStatus.read(context, rules: List<Rule>?, focus: FocusSnapshot?, now: ZonedDateTime = ZonedDateTime.now(), focusKnown: Boolean = true, rulesReadRevision: Long? = null): ProtectionSnapshot`

- Rules null means unavailable, not an empty list. Optional captured rulesReadRevision rejects a stale async rule-list revision; async callers must generation-check the underlying data and cancel stale paint.
- Snapshot: kind, headline, detail, permission (GRANTED/DENIED/UNKNOWN), connection (UNSEEN/LOADING/LOADED/FAILED/DISCONNECTED), consented, enabled, usageAccess (Boolean? from existing query; false is access not confirmed), rulesKnown, enabledCount, dueCount, readyCount, experimentalCount, interventionCount, pausedUntilMillis, verifiedAtMillis, nextBoundaryMillis, rules, rule(id).
- dueCount is schedule/work eligibility ONLY; readyCount is configured normal rules due for evaluation, not current blocking; experimentalCount counts enabled experimental configurations even when scheduled off or lacking access. interventionCount is attached proof and at most one normally. verifiedAtMillis is the last actual overlay attachment time during this loaded revision, not proof every rule works now; retained after detach only within the same live connection/revision, hidden after access revoked/off.
- Per-rule object: ruleId, kind, headline, detail, dueNow, nextBoundaryMillis, experimental flag.
- `ProtectionRuntime.subscribe(listener:()->Unit): AutoCloseable`: subscribe while UI resumed, unsubscribe during pause/destroy. Callback is only a change notification: coalesce it on main, don't rebuild all pages from inside the callback. Read status on resume, user changes, existing prefs/system events and a known nextBoundaryMillis deadline; never per timer-digit tick. Adapter does one permission and one Usage Access query per read, no polling. No new DB read when rules and focus snapshots already available.
- `ProtectionKind`: NOT_SET_UP, OFF, PERMISSION_OFF, PERMISSION_UNKNOWN, AWAITING_CONNECTION, CONNECTING, DISCONNECTED, RULES_UNAVAILABLE, PAUSED, NO_ENABLED_RULES, SCHEDULED, WAITING_FOR_STUDY, FOCUS_UNKNOWN, USAGE_ACCESS_REQUIRED, UNSUPPORTED, EXPERIMENTAL, READY, PARTLY_READY, INTERVENTION_SHOWN.

Connection precedence: settings unknown / not set up / off / OS grant denied or unknown / awaiting or loading / disconnected / failed/mismatched policy / paused / rule eligibility. A saved rule id does not produce a verified intervention. Unsupported rules, unknown work phase, incomplete permissions and selective content conditions remain explicitly non-guaranteed. No single global "active" assertion exists.

### Guard observations

- Existing service connect/reload/disconnect paths emit process-local generation-bound events. Matching rule revision is mandatory. Stale load or old service detach cannot publish into a newer connection.
- Record current rule id only from the existing proven-overlay path after actual native attachment. Clear after existing dismiss releases touch, detach, permission/consent change or new rule load. Adapter independently requires the current attached/visible reference, live service, consent, interactive/unlocked state, observed target and main-thread call. Worker snapshots **never** claim live attachment.
- Activity foreground/resume and existing permission/lifecycle callbacks remain responsible for re-reading Android state. No new continuous polling, permissions, processes, text scanning, network, persistent diagnostics, app-usage recording or prohibited locks. Existing guard_health_changed preference behavior remains unchanged; the new events are only in memory. The latest proof timestamp is not a browsing/history record.
- Only runtime attachment itself is asserted. It does not establish that every package or retail screen was blocked; experimental labeling remains mandatory even after one positive attachment.

## Decision log

| Decision | Alternative considered | Why selected / tradeoff |
|---|---|---|
| Central pure reducer + thin Android adapter | Duplicating conditional labels in Today, Rules, Settings | One deterministic truth, independently testable; no device behavior inferred. |
| Explicit load/revision/failed phase | Continue using connected flag alone | Prevents ready status before actual saved-rule load or after a read error. Adds tiny process-local event state. |
| Tri-state Accessibility evidence | Boolean false on query error | Distinguishes actual disabled from unverifiable. Existing boolean APIs delegate to GRANTED for compatibility. |
| `Ready to check`, not active | Green shield based on enabled rules or global permission | Eligible config and enforcement are separate. Slightly longer status copy is justified by avoiding false confidence. |
| Attach + current-view confirmation for a selected rule | Infer active from time window, last attempt, addView success or global event service | Stronger evidence for the visible intervention. Omits live claim off the main thread; conservative false-negative display is preferable. |
| Rule revision and generation guards | Best-effort callbacks with no ordering | Old worker or service callbacks cannot revive stale status. |
| In-memory event subscription, explicitly removed by UI lifecycle | Frequent UI polling or persisted diagnostic log | No idle wakeups, no extra retention or background process. A missed OEM event remains possible; state rechecked on resume. |
| Keep exact existing permission, strict, quota and window-policy behavior | Rewrite the guard to make diagnostics easier | User control and hard-won safety regression coverage remain intact. Hook notifications only after old overlay touch is released. |
| Count time due separately from ready/configured and actual confirmed attachment | Show one aggregate “active rule count” | Correct semantics even with mixed limits, schedules, unsupported modes and experimental rules. UI should hide counts when rulesKnown is false. |
| Clearly expose experimental configs even when permission off | Only label experimental rules when due | Avoids implying support changed with OS grant. Does not claim retail verification. |
| Optional revision on async rule snapshot | Accept stale worker rule lists silently | Prevents stale status from replacing a changed policy when caller has captured a revision. Caller still responsible for canceling old UI generation. |
| Schedule/phase/pause deadlines from existing domain | New background notification or exact alarm for diagnostics | Refresh only visible status at a real known boundary. No change to timer/guard timing. |

## Executed verification

- 1,032 assertions against production ProtectionState reducer/runtime tracker, including 960 combined prerequisite assertions and individual cases for load failure/revision mismatch/revoke/unknown/disabled/scheduled/strict work pause and breaks/experimental/unsupported/attachment-detach/generation cancellation.
- 81 unchanged guard decision contracts.
- Six of six previously established exact-method async usage-cache lifecycle fixtures on this isolated source.
- 14 static guard wiring tests, five new status integration/privacy/recovery wiring tests and seven static platform declarations tests pass.
- All native production Kotlin source typechecked with actual pinned Android API35 android.jar, staged lab-candidate resources, AAPT2 generated R and Kotlin 2.1.20 on final candidate. This is compile-only, not a signed build or device execution.
- Old baseline health method replay: all seven unsupported distinctions collapse to Connected; permission-off, not-connected, off and not-set-up still independently represented. 
- Source diff limited to eight files in changed-files.tsv. Pure GuardEdges, GuardUsageState, GranularClassifier, StrictFocus, Core, FocusStore, SessionStore, manifest, resources and all actual enforcement decision checks unchanged. No UI text/architecture files edited by this workstream.
- Narrow policy-snapshot method hashes need review/rebaseline for intentional diagnostic hooks in reload, dismiss, stopInternal and Platform.isAccessibilityEnabled; preserve the other existing enforcement and privilege fingerprints. Other agents own their source changes.

Run (from proposal dir):
```sh
T=${FOCUS_TOOLCHAIN:?Point at the pinned studyfocus-toolchain}
export ANDROID_JAR="$T/sdk/platforms/android-35/android.jar"
export KOTLIN_CLI_JARS="$T/kotlin"
python repro-baseline-health.py baseline --kotlin "$KOTLIN_CLI_JARS"
cd candidate
sh tests/run-protection-state-tests.sh
sh tests/run-guard-tests.sh
python tests/repro-usage-lifecycle.py
python tests/test_protection_status_wiring.py
python tests/test_guard_wiring.py
python tests/test_platform_contract.py
```

Patch: protection.patch (SHA256 bdfc8b04358af4a779c1a1bd785ed4d27032a80a798ef41f1887a127c23846ad). Apply to exact baseline with strip count 1, only in a new integration tree. New script runs with sh even if patch application does not preserve executable permissions. No commit, build signature or repository publication here.

## Acceptance and limitations

The integrated UI needs independent verification of every diagnostic label after permission off/on, connection failure/reload, enabled/disabled rule, schedule not due, focus break, missing Usage Access, global pause/expiry, and after returning from a harmless confirmed block. Ensure no status callback blocks Home/emergency or introduces redraw loops. Actual device retail app layout and Android 15 permission/OEM behavior, accessibility/large text across themes, frame-time deltas, latency, energy, APK signing/migration, and user comprehension are not verified by this host-only workstream. The prior baseline's 12 native scenarios remain evidence only for that exact baseline.

### Integrated response to a reported Android 15 / vivo blocking problem
The user's exact handset configuration/root cause was not established. Exact extracted production event routing reproduced six failures on old and pre-fix candidate (20/26) and the limited correction passes 26/26: unrelated/null/system-tagged window-state events can no longer erase an otherwise currently proven visible target or miss discovery of the current focused target purely because event package differs. All existing strict focused-window proof, eligibility, safe recovery, and unrelated content-event filtering remain unchanged. This may address event ordering on some OEM flows but is **not proof** of a real Vivo fix. The selection setting and manager's bound-service evidence are read separately for only the own component. Selected but unbound reports awaiting/disconnected, contradiction/malformed/unavailable evidence remains unverified; no permission grant, bypass, writes or global battery setting changes. Pure protection-state contract expanded to 1,062 assertions. Direct stock App Info shortcut is opt-in user navigation; actual per-app Funtouch controls vary. Actual retail-app and physical device compatibility remain unverified.
