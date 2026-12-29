# Student Focus Round 06 | Independent rule-editor and optional recovery audit

**Isolated source-only candidate.** No signed APK, phone settings, Android grant, actual app intervention, user data, or device upgrade. Actual production Kotlin/Java-backed Android Views and Android framework classes in isolated Robolectric 4.15.1/API30 and API35; synthetic SQLite fixtures. This is not a physical Vivo result.

- R5 base integrated commit a2c8f110715eb311fa30eb0d12ec0626880f71a6; exact previous compiled jar 1b8a704e619614f15fd4611d975a49422cc5d48610b00703c5fc81197712a233.
- Isolated corrected Kotlin app.jar e4fbd4610d5a761dea4b31f5434eb963ebb5ad3a70bebce00fab9647feb29f5a, compiled resources byte-identical 33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089.
- Stale control/dialog patch (MainActivity only) SHA-256 5cd5cc9bd4b3adffb42a26368c6011578fc82431b74742d6653c68a4f019a916.
- Separate protection-metric fail-open patch (Insights, History and badge read-only state/labels) SHA-256 97a6ceb8970af1b3637fb019a3c572ecce12eb605e8abe030bbb7e464c65695f.
- Actual pinned SDK35 AAPT/Kotlin/D8, alignment, manifest/permission and ZIP integrity checks passed. Outputs remain unsigned.

## Matched defects and corrections

| Exact compiled test | Prior R5 API30 | Prior R5 API35 | Isolated correction API30/API35 |
|---|---:|---:|---:|
| Stale rule/state action replay hazards | 6 reproduced | 6 reproduced | 0/6 hazards each |
| Unreadable future protection DB → Insights crash | reproduced | reproduced | both repaired |
| Intentional editor/recovery controls | 15 checks passed | 15 checks passed | 15 passed each |
| Budget, consent, overlap, civil schedule / stale ordinary edit controls | 18/18 | 18/18 | 18/18 each |
| Future-protection-DB preservation and independent recovery | 9 checks | 9 checks | 13 checks each |

Base JUnit comparators deliberately assert the observed old failure; their exit-zero verifies reproducibility, not that old hazards are absent. All six isolated corrected JUnit method invocations (three per API) and all six baseline comparator invocations completed as expected. Test counts are shared synthetic fixture assertions, not physical-device trials.

### Six stale callback hazards
Each was reproduced using retained actual View/Dialog callback delivery in a synthetic JVM. This challenges robustness against stale/queued calls; it is **not** evidence that a particular physical double-tap will necessarily deliver an obsolete view event.
1. A dismissed new-rule Save listener accepted a second invocation and created two rules/two revisions.
2. A Save listener from a replaced earlier editor accepted a write after a newer actual editor was opened.
3. A retained previous “Turn protection off” click toggled local protection back ON after the original OFF.
4. The already-consumed old OFF could act again after a later deliberate new ON.
5. A retained old Pause listener resumed protection immediately after the first pause.
6. A delayed positive callback from a cancelled rule-delete confirmation removed the saved exact row despite Keep.

Corrections retain local current rule-editor and confirmation identities, reject callbacks from dismissed/replaced editors or ended Activity, and consume a Save only on successful commit (validation or failed save allows a normal retry). Delete requires a current still-showing confirmation and retains the exact-row check. Settings master and pause target the rendered explicit state rather than toggle whatever has since happened; stale/detached/consumed action is ignored. A fresh explicit Save (including a deliberate second rule for same package), ON, Pause, Resume and exact-row Delete all still work. No new privilege, no GuardService/lifecycle or permission-policy changes.

### Budget, selective consent and overlapping civil windows
The real rule-editor dialog accepted a valid 45-minute LIMIT while Usage Access was explicitly denied by the **simulated AppOps service only**; rejected a zero budget, and did not create local protection opt-in or grant. Saved actual Bedtime preset retained 22:00→07:00 and all seven weekdays. A distinct overlapping BLOCK rule persisted independently. The actual saved window's predicate was checked through New York spring DST gap, repeated fall offsets and exact end-exclusive 07:00 boundary. Selective editor rejected unconfirmed target comparison, reset its checkbox when switching to another selective mode, rejected a full URL rather than storing it as a plain domain, and accepted one valid explicit target. A stale ordinary edit could not overwrite a legitimately modified saved rule. Overlapping saved rules without grant still did not claim active enforcement.

### Unknown protection metrics must not crash or invent zero
A disposable **future protection database version 2** with a sentinel row reproduced an actual old Insights navigation exception on both APIs: SQLiteException “Can't downgrade database from version 2 to 1,” from the optional intervention count read. In the old candidate, actual Rules correctly reported unreadable, Settings Pause/OFF remained usable and independent study timer could start; entering Insights failed.

The separate corrected read path shows explicit Intervention count/history unavailable instead of zero/empty chart, preserves earlier study history, allows actual History and study Badges, and labels the unknown rule badge and protection-retention status. Current study timer identity and sentinel future DB version/row remained untouched. Nothing is downgraded, deleted or repaired silently. Existing independent study metrics remain separate; no new data export capability or provider work.

## Established regressions also rerun on isolated correction
- 44/44 prior Calm UI flow checkpoints across two APIs.
- Four separate negative controls (unknown newer study database and no real protection grant).
- 24/24 prior actual voluntary Settings recovery checkpoints.
- 4/4 prior actual rule editor exact disable/CAS and legacy unsupported field-row tests.
All passed. These matched host tests do not prove physical app switching, retail layouts or Android Settings grant delivery.

## Explicit remaining limits / next test hypothesis
- Physical Vivo Y28 5G Android15, actual rapid input timing/stale callback delivery, live selective blocking, notification/battery behavior and exact signed migration remain unverified.
- No rollback path or downgrade was executed on the user's data.
- A fresh untested hypothesis for a later, separately authorized pass: parent rule-editor callbacks during a still-showing nested time/day/preset/delete modal. The present correction tests dismissed/replaced top-level editors and canceled current delete confirmation. Do not assert nested-modal behavior fixed or broken until separately reproduced. No speculative R6 change made for this additional condition.
- Other merged patches need exact integrated rerun; the above results are the isolated dialog/control and optional-metrics correction.

## Replay and artifacts
Copies of the two separate patches, synthetic Java fixtures and older regression helpers accompany sanitized checkpoint logs. Use the exact compiled inputs identified above, staged Android resources/manifest, pinned Kotlin stdlib/SDK35 and the verified Robolectric dependencies with instrumented API30/API35 Android bundles in offline mode. Run the RuleRecoveryEdgesQA methods separately per API and set -Dqa.fixed=false for R5 comparator, true for isolated corrected candidate. Do not treat exit-zero in comparator mode as absence of the expected defects. No APK/signing artifact or real user records included.
