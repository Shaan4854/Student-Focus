# Round06 independent study archive recovery and provider failure QA

Base: exact R5 source-only a2c8f110715eb311fa30eb0d12ec0626880f71a6;
compiled app.jar SHA-256 `1b8a704e619614f15fd4611d975a49422cc5d48610b00703c5fc81197712a233`
and linked resource APK `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`.
The patch was compiled in an isolated class overlay of the two changed source
files and the unchanged StudyLaunchPlan source needed by the standalone
compiler. This is not a signed app or an installed device build.

## Reproduced deficit

The legacy and current native SQLite planner schema stores the exam date as
non-null TEXT, with no SQL date validation. Normal public writes create
canonical LocalDate text; the defect was reproduced with an explicitly injected
malformed persisted legacy-style value `2025-02-30` in a disposable native SQLite
fixture. This is not a claim that a normal app action or R5 database migration
generated the malformed row, nor an observation on a user's data.

In exact R5, exportJson calls plans(), which parses the stored text as LocalDate.
DateTimeParseException prevents the *entire* export even though the finished
journal, other plan, weekly slot, and malformed original row remain readable.
Calling the actual export result handler with a synthetic content URI produces
the ordinary export-failed toast and writes no output. Selecting another location
cannot repair the underlying date.

## Small independent patch

- Only SessionStore's archival serialization and FocusPages's finishExport
  result notification change. Query the exact same ordered planner fields from
  SQLite, preserving the original recorded date verbatim. Validate date only for
  the recovery warning; catch DateTimeParseException specifically, not every DB
  error. No update, deletion, omission, normalization or migration of a plan.
- Ordinary valid exports still have the original five v2 root fields, identical
  value semantics/order and privacy scope. Preserve the format string
  `study-focus-ledger-v2`. In the abnormal readable-date case *only*, add a
  root `warnings` array holding an object with code `invalid_exam_day`,
  affected-row count, and a generic recovery explanation. This is an additive
  warning extension for the human-readable archive, not a new import/restore
  protocol. It does not include personal subjects, row IDs, or additional
  diagnostics. There is no promised JSON importer or recovery of an unreadable DB.
- Actual content URI writing still obtains the archive before opening the
  output stream, writes and flushes bytes, and closes the stream. Only after all
  complete successfully may a toast report export success or success with
  warnings. Cancel and non-content results, original error reporting,
  write/flush/close failures, and offline/no-extra-permission policy preserved.
  Structurally unreadable/missing table causes full failure, not invented empty
  arrays or a falsely complete archive. A provider can leave a partial file
  after an error; retry with a user-selected location. We do not automatically
  delete provider files or claim atomic document-provider writes.
- No changes to journal SQL, lifecycle checkpoints, planner schema, retention,
  settings, unrelated counters, public UI controls or app features. Ordinary
  existing export snapshot may settle a completed timer or apply its normal
  trusted retention policy; not a new side effect. No real personal data used.
- A malformed persisted plan remains invalid for functional planner reads;
  `plans()` still throws the reproduced parsing exception. The separate Plan
  screen is not repaired here (source-level call to plans() without recovery
  is a residual UI risk; not a claim independently reproduced on a phone). This
  patch is for readable archival recovery, not fixing every arbitrary corrupted
  SQL value. Structural read errors still use the existing general failure
  message; no broad exception-swallowing around archival database reads.
  Multiple simultaneous document-picker exports, true OS picker lifecycle and
  process death during external-provider writes are not covered here.

## Executed validation

Actual compiled classes on Robolectric Android-shadow API30 and API35 with
native SQLite, synthetic app context and synthetic registered ContentResolver
output streams. Neither an actual OS picker/emulator nor physical phone,
production document provider, real personal data, install or upgrade.

- Each API baseline **39/48**, patched **48/48** (total 96/96; eight native JUnit
  invocations). Nine equivalent baseline failures are the malformed-date archive
  retrieval/notification assertions; unrelated native controls already passed.
- Normal valid export (19/19 each): original five root fields, exact 2345 ms
  Unicode journal, planner and weekly archive, no live-session/private-pref
  leakage. Actual result handler writes and closes a fixture content URI before
  claiming success. Cancel never writes, non-content rejected. Partial-write and
  close failures report failure and preserve all records.
- Malformed readable archive (3/12 -> 12/12 each): full archived groups and raw
  invalid literal, valid plan retained, explicit warning code/count and user
  warning notification, no live/pref leakage; malformed row remains unchanged.
- Structural and warning-write failures (8/8 each): user-selected synthetic
  content URI failure remains failure with local records preserved. Test-only
  renamed planner table causes read failure and no output opening, existing
  rows preserved and original fixture table restored.
- Archive transaction/retry control (9/9 each): an actual native SQLite trigger
  rejects deleting the live row after the journal insert. Transaction rolls
  back insert, retains same live UUID. Once injected fault removed, explicit
  retry records exactly one work receipt of 4321 ms and removes live row. A
  partially failed export then successful new-URI retry preserves one exact
  receipt; no duplicate or deleted study history.
- Inherited native LedgerQA exactly **89/89 each API**, total 178/178, 12 JUnit
  invocations, on this isolated overlay (original 27 valid fresh/identity/normal
  archive, 15 v1, 16 v2, 23 related migration/rollback checks, 5 future refusal,
  3 old retained records). Uses unchanged original historical SQL fixtures.
  All actual merged candidate checks should be repeated before public source push.

## Provenance and reproducibility

- Patch SHA-256: `7b700e148b0cde10ed07333802a241a6c69ee98c8a2d68ceb070a71e0d5c444f`.
- SessionStore.kt old `80de7e781c52a0418d5185ca483b16447b061c122d2e4fdedc4fc650497d2909`,
  staged `a824881a4d813f381539519397cba613082318747d54f8a98ec4acf7f58a194b`.
- FocusPages.kt old `f1351f2ae8ee4aef8ee947df3fe30c5ff3ea86c8045936b3beb064042c1d2756`,
  staged `2bc20ceda95d5f56bf2ec464d33209e816d8c882f364b92f3def902f92f214ee`.
- Isolated compiled overlay SHA-256:
  `8c69c4554d0f463531028ebd3dff1d054e0b26e18f793b16fce14f4396dc4017`.
  Compiled with Kotlin CLI 2.1.20, SDK35, original R5 class jar as friend module,
  plus unchanged StudyLaunchPlan source for top-level symbol metadata.
- Fixture SHA-256:
  `a26c2c3fa22d2bbb5489a7e20b4a5208ef8f05cd4a83ba54993af91bf0863739`.
- Place ArchiveExportQA.java and run-archive-export.sh together. Run using
  QA_DEPS (Robolectric 4.15.1/JUnit/transitives), PLATFORM_JAR (exact target
  merged class jar), ANDROID_JAR (SDK35), KLIB (Kotlin stdlib), ROBOSDK
  (instrumented SDK30/35), PROPS (matching generated Android resource config).
  During isolated before/after, overlay jar precedes original class jar in
  PLATFORM_JAR after patch. The runner is offline; it uses no user data or
  actual document service. API35 host JDK21 file-descriptor interceptor needs
  the included --add-opens standard library flag. No product changes for this.
