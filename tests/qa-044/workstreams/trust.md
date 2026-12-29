# Student Focus 0.4.4 workstream: permission trust / rule templates / planner

## Baseline and evidence

- **VERIFIED:** Frozen Source-QA archive SHA-256 `2d90c521b3e49c21c54f9fe493acb0fb901cb97b28dc24692a10b1355ffa0cff`; ZIP CRC passed. Extracted separate baseline and candidate under this directory. Read all five pages of Student Focus UX Motion Research Plan and the full ADVANCED directive, inspected p.2 actual 12-theme screenshot sheet, feature-acceptance matrix, previous QA and relevant native source.
- **VERIFIED source:** 0.4.3 timer needs no grants; app permission consent is explicit, field rules require additional consent, no actual protection proof from a saved rule. Rules screen used broad “Distraction shield” and count even when not connected. Settings buried state after appearance settings; old `health()` provided basic connectivity, not rule/schedule/usage evidence. Plan and weekly entries offered Start/Delete via a second dialog; no edit methods in SessionStore. The seven-across weekday row was potentially too narrow. Old Start called SessionStore.start but didn't check result. No overlap explanation. These are source observations, not fabricated usability task scores.
- **VERIFIED runtime (prior report only):** exact 0.4.3 Android 11 AOSP disposable emulator had 12/12 completed scenarios, including no autopermission/autoplay, strict timer, fixture blocking and Settings recovery, Admin consent/removal, and 12 theme Daylight/Midnight Today states; recorded in frozen prior `tests/feature-acceptance-matrix.md`. Not evidence for this new candidate.
- **INFERRED risk:** 650ms single admin status refresh may precede asynchronous removal; status UI appropriately reports request, not a guarantee. Repeated OEM permission/connectivity anecdotes suggest explain these separately, not assume all Vivo phones have a defect. Narrow weekday cells and long permission controls likely need large-font testing.
- **UNTESTED:** actual new screens on physical Vivo Y28 5G Android 15 or emulator; 200% large font/48dp effective targets with runtime layout; direct usability timer clicks; real third-party filters and exact OEM behavior; measured frame timing/battery. No shared emulator touched, no GitHub changes.

## Changes (isolated, not original checkout)

1. Authoritative `ProtectionStatus.read` single adapter drives actual health/status for Rules and Settings. In-place label refresh bound to persistent shell's lifecycle/model/deadline hook rather than periodic re-render. Uses `rulesKnown` to avoid misleading zero counts on failed read. Distinguishes current verified intervention vs ready/due configuration and last confirmed intervention. Existing session, guard behavior, permissions, manifest, admin and notification policy code unchanged.
2. Local on-demand Protection Diagnostics modal (fresh check timestamp, accessibility OS permission, service connection, usage permission evidence, independent Quiet notifications and optional Device Admin, authoritative enabled/due/ready/experimental counts, active/last confirmed intervention, next scheduled check, rule statuses, stock-settings recovery). Explicit Refresh action rereads evidence; no additional background observers or polling. Displays only user-configured app labels and rule status; no observed private contents, no network. No blanket claim of operation or battery savings.
3. Settings top-level Protection center, optional controls grouped; Accessibility disclosure explains screen access, local processing, no log, separately optional site/creator consent, native grant and deny/cancel. Usage Access separate disclosure. Device Admin deactivation request + stock Security settings fallback; no permanent lock or enforcement. Quiet controls use existing user-owned rule and manual recovery. Timer remains usable without grants. Separate quality preference (High/Balanced/Light, honors actual runtime profile), Reduce Motion, haptics opt-out respecting Android, and Study suggestions default true (local prior plans only) wired to other agents' interfaces.
4. Editable During study / Morning / Bedtime drafts, default morning 06–09, bedtime 22–07 next day, every day unless edited. App selection, date/time, weekdays, behavior and numeric limits remain editable. Human-readable live preview shares actual pure schedule representation used on explicit Save. No writes/grants from choosing template. Unrecognized/experimental labels unchanged; field opt-in required. Saved-rule stale editor is checked before update/delete; existing field-rule opt-out preserves old settings and never demands new consent.
5. Planner cards expose visible Start and Edit. Actual same saved plan/slot rechecked before `SessionStore.start` and start result inspected; a live timer is never silently replaced. Add/Edit share same forms; Delete remains separate confirmation; stale edits atomically compare existing row values plus ID, not delete/reinsert. Same schema, identities, capacity and export format. Weekly day selection persists only on user interaction, two layout rows (4/3) instead of seven narrow targets; explicit overlap warning with user-controlled Save anyway, no automatic timer or alarm.
6. Existing Study Timer, journal/archive, settings reset, permission and enforcement implementation otherwise deliberately untouched.

## Decision log (with alternatives)

| Decision | Why | Alternatives rejected |
|---|---|---|
| Permissionless timer and in-context grant | Study-first, voluntary, no unnecessary prompts | Mandatory setup carousel/one-click bundled grants |
| One shared authoritative status + dedicated diagnostics | Honest distinction between local rule, connection and observed proof; local inspectable evidence | Generic shield success badge / duplicate guessed guard states / periodic checks |
| Keep diagnostic modal on-demand | Easy to close and refresh, no extra subscription/lifecycle leakage; shell keeps main status live | New top-level nav section or always-running permission monitor |
| Stock Android Settings recovery | Respect device controls and fail-open policy; action remains possible even if guard unavailable | Admin persistence, changing launcher, suppressing security prompts |
| Calmer utility rows vs art cards | Functional copy contrast and lower decoration; preserve themes | Every status row textured/animated or generic neon dashboard |
| Presets begin an editable draft only | Fast setup without hidden assumptions, applies exact existing schedule model | Auto-create rules, grant permissions automatically, irreversible defaults |
| Morning 06–09 & bedtime 22–07 | Readable example defaults only, editable; overnight semantics explicit | Pretend these times match student's personal routine; fixed noneditable preset |
| Existing-table compare-and-update | Preserve ID, row count, 50-item capacity, journal, export; stale dialog rejected atomically | Delete/reinsert with data-loss window or new schema/duplicate record |
| Direct Start + explicit Edit | Reduce action taps and avoid destructive overflow menu; current session check prevents replacement | Force a modal to start every time, ignore failed start |
| Weekly 4+3 rows | More room for at least 48dp targets on affordable widths, understandable labels | Seven squeezed columns or hidden horizontal carousel |
| Overlap warning with explicit Save anyway | Student can plan alternative sessions, no fake alarms, preserve flexibility | Silently override/delete overlaps, prohibit all overlaps |
| Scoped animation quality controls | Integrate shared motion architecture and respect reduced motion/OS settings | Always-on effects or hidden global quality mutation |

## Tests performed (candidate host or actual SDK, not phone)

- `run-boundary-preset-tests.sh`: **31/31** pure Kotlin contracts (schedule defaults, ID and type preservation, custom validation, human preview, weekdays/overnight/work gates, half-open weekly overlap including Sunday→Monday, invalid input).
- `test_trust_planner.py`: **4/4** source integration and executable SQLite checks (exact existing UPDATE compare predicates, stale write rejected, unchanged journal/ID/tables/50-row capacity, explicit start/overlap).
- `test_rule_editor_recovery.py`: **3/3** existing recovery contracts preserved; field revocation does not demand new opt-in; no silent field edits on revocation.
- `test_quiet_integration.py`: **2/2** existing UI/reset/receiver privacy contracts preserved.
- Actual Android SDK35 native resources link + Java R class compile + Kotlin compilation of isolated copy using actual sibling ProtectionStatus/State/Guard/Platform/FocusStore, MotionPolicy/NativeMotion/UiKit/SceneDecodeQueue and the actual motion shell MainActivity patch and StudyLaunchPlan helper: PASS (no emulator or APK install).
- No APK signed here; root release integration performs unified full build/test, actual runtime captures, signing and migration. No changes to original source or GitHub.

Reproduce host tests from workspace root:
```sh
FOCUS_TOOLCHAIN="$PWD/student-focus-041-work/studyfocus-toolchain" bash ux-044-proposals/trust/candidate/tests/run-boundary-preset-tests.sh
PYTHONDONTWRITEBYTECODE=1 python3 ux-044-proposals/trust/candidate/tests/test_trust_planner.py
PYTHONDONTWRITEBYTECODE=1 python3 ux-044-proposals/trust/candidate/tests/test_rule_editor_recovery.py
PYTHONDONTWRITEBYTECODE=1 python3 ux-044-proposals/trust/candidate/tests/test_quiet_integration.py
```

Integration patches under `patches/`: apply from frozen source root with `patch -p1 < /path/to/patch` (the three shared files have separate, scoped hunks). SessionStore update methods only; FocusPages planner/addPlanner/addTimetable plus dedicated helper methods only; MainActivity health helpers/rule and settings functions only. Include new Kotlin modules and tests. All original resources/manifest unchanged by this workstream. Do not overwrite the other agents' whole shared-file copies.

## Acceptance to confirm on exact integrated device

1. No-permission fresh install -> quick start/pause/end; permission denial/cancel never opens Settings automatically or disables timer. Save a draft while no grant -> accurate rules/diagnostic state.
2. Choose each preset, inspect human summary, modify weekdays/time and number, cancel and verify no new row; save and re-open exact fields; overnight weekday true schedule; invalid same endpoints rejection.
3. Accessibility grant/revoke while rules/setting visible, permission-on disconnected vs connected/no rule/schedule/ready distinction; actual guard escape immediately; optional Usage/Admin/Quiet independent. No misleading 'active' status if read unavailable or no confirmed intervention.
4. Plan create, edit same existing exam date/subject/duration, cancel, history retained, one-tap Start matching plan; while active no replacement; edit weekly slot across day and confirm selected day, overlap warning cancel/save-anyway; 50 existing rows still editable.
5. 200% font/small screens/large text, Daylight/Midnight in all six themes, visible controls, TalkBack labels/recovery/weekday selected state, motion disabled and system saver. Funtouch-specific real connectivity and power remain to be measured, not inferred.
