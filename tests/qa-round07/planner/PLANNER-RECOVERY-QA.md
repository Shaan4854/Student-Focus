# Round 07: reading a planner with one invalid stored exam date

**Source-only candidate.** Baseline: Student Focus Round 06 commit
`510a4c566cafbd9e2d3962212702501c818738a6`, recovered from the exact canonical
source ZIP (SHA-256 `ea646aba70b9261f87e43be1a071de6f4a79aece187f3ee0514881c36d9563e0`).
This result concerns an exam-planner read path, not the selective app blocker.

## Reproduction and impact

Two real exam plans were saved through the app's data path in a disposable
native SQLite test database. One day was deliberately replaced with the
non-null text `2025-02-30`, which neither the existing schema nor its historic
versions prohibit. On the unchanged baseline, navigating in the actual
MainActivity to Plan aborts with DateTimeParseException on both simulated
Android 11 (API 30) and Android 15 (API 35). It fails even though the other
date is valid and both original rows remain in storage. This is a synthetic
legacy-data condition, not evidence that normal app writes, migrations, or
Shaan's phone produced it.

## Candidate behavior and trade-offs

- Read once, retain valid countdowns in existing order, and classify only a
  DateTimeParseException as one unusable date. Keep every original row without
  rewriting, guessing, or silently discarding any. Valid-only consumers such as
  suggestions are never handed an invented date. Capacity continues to count
  *all* stored rows, not just rows with a usable date.
- People can still study from a valid plan. An undated row displays its subject
  and “Date unavailable” instead of a countdown, plus an explicit, accessible
  “Choose exam date” action. Fifty unusable rows are not presented as a new or
  empty planner. No controls or recovery warnings are added to a healthy row.
- Date changes require the system picker and **Save date**. The initial picker
  date is not treated as a recommended date or persisted on reading, opening,
  or cancellation. Update only the day, matching the prior ID, subject, raw
  day, and goal atomically in SQL. A canceled, dismissed, detached or stale
  callback cannot overwrite a changed record; the pre-existing nonrecycling-ID
  migration is unchanged. Alternatives rejected: dropping malformed rows,
  replacing them with today, modifying storage automatically, changing the DB
  schema, or making an export the only way to see the rest of the planner.
- A structurally missing/unreadable **plans table** stays a data-layer error;
  the Exams surface reports unavailable with Retry rather than an empty/saved
  state. The independently readable Weekly page remains reachable. An export
  of a structurally unreadable table still fails; readable invalid text still
  exports exactly through the existing R6 warning path. This change does not
  attempt to repair a wholly inaccessible ledger, interpret corrupted fields
  other than exam day, or introduce a JSON importer or restore mechanism.
- Unchanged: storage schema/version, all DDL and migrations, archive format
  and serialization, Preferences/permissions, scheduler, consent, background
  services, updates, accessibility tree reading, retention, live timer and
  history. No background polling or network. No release signing.

## Scope of evidence

Actual app Kotlin classes, Android Views/DatePickerDialog and SQLite in
Robolectric 4.15.1 using native SQLite/graphics; no emulator, physical phone,
real user data, physical screen reader, OS upgrade, real external document
provider, battery or on-device performance measurements. Both inputs rebuilt
from audited source; ZIP class-entry mtimes affect app.jar file identity.

- Baseline app.jar `911697a37651633ddb54a7fd0a1f20d361f4eb70352d7b1aa1ade645660b7caa`.
- Isolated candidate app.jar `8f5fa788a30eb9c4977637405638dffa258e21a9f1753bab5d2214e3920bccea`.
- Both linked resources APK `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`.
- Candidate SessionStore.kt `aeddb019640dd0b2a2c9e6b2fdcf443e3a7718f0374a25133b91dbbee30d907a`;
  FocusPages.kt `c6d777abf063da25ea9728e38f171f0517fcc710073cde98df0c6547ab30b19b`.
- No signed or unsigned APK is included for installation. Internal unsigned
  AAPT2, Kotlin 2.1.20, D8, zipalign, packaged platform and archive integrity
  checks passed. Keep stable releases and signing identities separate.

## Replay

Apply `planner-recovery.patch.txt` with `patch -p1` to a new copy of the exact R6
source. The patch also updates one explicit theme-regression hash, since this
intentional nonvisual change modifies SessionStore. The migration gate pins
only the newly reviewed read/recovery region separately; it verifies the exact
prior bytes both before and after it and preserves the R6 archive-tail digest
and independent historical DDL/fixture checks.

Build baseline and candidate to separate absent directories using their
existing `tools/compile-only.sh`. Set absolute `FOCUS_QA_COMPILE_DIR`,
`FOCUS_TOOLCHAIN`, `FOCUS_ROBO_QA_HOME` (subdirs deps/ and android/), and
unique `FOCUS_QA_OUTPUT_DIR` for each replay. Run
`QA_CONTRACT=baseline bash run-planner-recovery.sh` on R6, and
`QA_CONTRACT=candidate bash run-planner-recovery.sh` on the changed build.
Baseline explicitly expects known failures, so its green suite does *not*
claim a working baseline. Two earlier candidate mixed-case harness failures
were caused by the previous test leaving Weekly selected in the fixture. The
final script explicitly resets the sub-tab and settles native layout before
checking views; production was not changed to make the assertion pass.

For inherited suites use the unchanged R6 archive and R2 ledger native
runners, their historical fixtures, and the exact compiled candidate.
On JDK21 use `--add-opens=java.base/java.io=ALL-UNNAMED` for strict host
file-descriptor interception. For host gates run
`python3 -m unittest discover -s tests` and
`python3 tests/qa-round02/check-planner-migration.py .` from the candidate.

## Executed results

| Scope | API 30 | API 35 |
|---|---:|---:|
| Baseline defect reproduction + ordinary controls (3 JUnit methods per SDK) | 12/12 comparator checks | 12/12 comparator checks |
| Candidate mixed valid/invalid and explicit-repair controls | 17/17 | 17/17 |
| Candidate all-undated and 50-entry cap | 8/8 | 8/8 |
| Candidate normal and structurally missing plans table | 9/9 | 9/9 |
| Inherited archive/recovery/provider-error suite | 48/48 | 48/48 |
| Inherited native ledger/migration/data-integrity suite | 89/89 | 89/89 |

Candidate: **68/68 new checkpoints, 274/274 inherited, 26/26 JUnit invocations**.
The mixed case performs normal start on the surviving Physics row, confirms a
35-minute real stored timer, and verifies the malformed neighbor and history
were not changed. A canceled picker and an explicitly replayed late positive
callback leave the raw value intact. An intervening subject change rejects an
old picker; a fresh picker saves 2028-02-29 on the same row without changing
its time allocation. Healthy archives retain their exact five-key root. The
separate baseline run used the same Java fixture with baseline expectations.

Host Python suite: **95 passed, one optional skip**, out of 96, after independent
review of the single expected changed theme pin. The focused migration source
and host SQLite gate passed with historical DDL/fixtures unchanged. Initial
host theme-pin failure was retained as evidence of the guard doing its job.
