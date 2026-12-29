# Round 02: planner identity and study ledger integrity

## Concrete defect (reproduced)

The exact compiled Student Focus 0.4.5-calm.2 class input (SHA-256 `2cb6441f39cd878cc2302a55848bcb87f3192ad3c8c7b761d12af2bec9f400ff`) uses old SQLite ledger schema v2. Exam plan and weekly block IDs are `INTEGER PRIMARY KEY` without AUTOINCREMENT. SQLite can reuse the highest deleted row ID (and reset to low IDs after every row is deleted).

1. Read a saved exam plan as an expected row, delete it and re-create the same displayed values. Native SQLite reuses its ID.
2. Call the original optimistic update with the old row. Its where-clause compares ID and values, which now match a logically different record. It succeeds and changes the replacement.
3. The same occurs with weekly slots, and IDs can be recycled after full ledger erasure.

This violates the store's documented stable identity and stale-action rejection contract. The six mismatch assertions per runtime measure one shared identity defect, not six unrelated user issues. A stale dialog overwriting a logically recreated row is an important data-integrity edge; the exact store-level sequence is reproduced. We **have not** demonstrated that an ordinary old dialog can remain active through a recreate/delete sequence on a physical phone. Single-thread modal UI, activity recreation/drop, and equal displayed values lower everyday likelihood. Severity: P1 integrity improvement; not an emergency security flaw or evidence normal edits are lost.

## Proposed patch and alternatives

`planner-identity.patch` changes only SessionStore's ledger database version 2→3, both planner ID declarations, and the explicit migration. It keeps the same DB filename/package and reads the exact same timetable/journal/export schemas otherwise. Fresh installs use AUTOINCREMENT. v1→v3 creates its previously absent weekly table directly; v2→v3 migrates each planner table in the Android SQLiteOpenHelper upgrade transaction. Existing IDs and fields are copied with named columns, and old planner tables removed only as part of the successful transaction. The journal, live row, indices, retention logic, media, rules, permissions and network policy are not rewritten. Unsupported upgrade/downgrade throws rather than silently resetting data.

- **Selected:** AUTOINCREMENT provides durable identities, safe across process death and deliberate history deletion/recreation, with at most two tiny allocator metadata rows and at most 50 plans/slots each. It does require a schema migration; do not ship from synthetic tests alone. Old IDs deleted *before* migration cannot be recovered; a signed app update closes old UI state, assigns current rows' retained IDs, and prevents future reuse. There is no import feature; the existing JSON v2 remains a readable partial archive, not a restore mechanism.
- **Alternative:** process-local planner revision/token included in expected row plus increment on all planner mutations. Avoids schema migration and no persistent allocator metadata. Protects currently live dialog references because they die with the process, but may over-invalidate unrelated edits, still recycles stored IDs across process restarts, and needlessly complicates action equality. Better if migration risk is judged disproportionate to the demonstrated edge.
- **Rejected:** deleting or rebuilding the entire study DB; destructive and unnecessary. Random positive IDs without durable collision/reuse guarantee are less explicit than SQLite's allocator.

Privacy: after deleting all study rows, `sqlite_sequence` stores only the maximum issued ID for each table, not a plan/subject/date, journal entry, app rule or personal text; it reveals a rough historical allocator high-water count. Existing FocusStore rule table already uses the same SQLite behavior. This is an intentional operational metadata retention trade-off for data integrity, not a hidden study history. Physical forensic erasure/page sanitization or deleting prior user-chosen exports are separate and not claimed. If every historical metadata counter must be erased, choose the transient revision alternative.

## Executed tests

The tests use actual compiled application methods and Robolectric's Android SQLite **NATIVE** mode with synthetic, isolated fixture databases. No genuine user's study records or phone were read or changed.

- Earlier compiled class, API30 and API35: **19/25 each**; six expected identity violations, not unrelated regressions. The other nineteen checks passed: valid/invalid current edits, precise Pomodoro pause and resume with work/rest calculation, Unicode literal rows and bound predicates, true receipt identity, export schema/content, history deletion semantics and privacy exclusions.
- Staged patch, recompiled only SessionStore.kt against the earlier release classes/SDK35 and run before those exact classes on the classpath (not a signed APK). **89/89 assertions on each API 30 and API 35**; JUnit 12 test invocations passed. The same 25 fresh baseline assertions improved 19/25 → 25/25 per API, before adding allocator metadata checks and migration cases:
  - 27/27 fresh schema and planner identity / timer / export / reset. Exact work receipt = 100,021 ms, preserving the string with Devanagari/emoji and quote; live timer, internal identity, unrelated preference and protection app labels omitted from export. After clear-all, no live/journal/plan/weekly records left; allocator metadata only. Subsequent planner IDs not recycled.
  - 15/15 v1→v3: exact 50 original exam IDs/subjects/days/goals, created empty weekly table, 2 archived entries and active same-boot timer preserved, journal indices/constraints preserved, export intact, no legacy backup tables, SQLite integrity check.
  - 16/16 v2→v3: above plus exact preservation of 50 pre-existing weekly entries and their IDs/weekday/time/length, allocator high-water initialized correctly above current max, and reopen continuity.
  - 23/23 injected v2 upgrade failure: an existing synthetic second-table rename collision forces a failure after first table's copy/drop work; original v2 schema/version, both tables, active timer and journal remain. First rename rolled back. Removing only the fixture-owned conflict then retries migration successfully.
  - 5/5 unsupported future version refusal: no destructive downgrade; old data/version intact.
  - 3/3 legacy retention uncertainty: a 410-day-old journal record remains immediately after migration and after a minute of uptime with insufficient trusted date evidence.
- Regression on isolated patched source: original SessionStore source probe with host native Python SQLite **104/104**; prior planner SQL/wiring suite **4/4**. The prior planner suite 4/4 passes unchanged. The narrow `theme-contract.patch` updates only the SessionStore hash and its explanation after review. Its theme suite passes. The older qa-044 preservation checker and its historical report remain unchanged: correctly flagging a schema change requiring explicit review is not a failure to fix. `check-planner-migration.py` uses pinned separate `legacy-ledger-v1.sql` and `legacy-ledger-v2.sql` fixtures to verify v3 fresh DDL differs only by the two planner allocator clauses, permanent DB identity remains the same, exact migration SQL, and every byte outside the Ledger schema class remains untouched (non-DDL digest `4cbdff40f0c6212546eff94e2ac9547e37a31398f484579b90b5420993966a60`). The native tests read the same historical fixture files.
- No real native operating-system emulator install/upgrade, user data, physical device migration, OS Backup, actual signing, release publishing or performance/battery test performed for this isolated patch. Only a same-package/same-signature approved install track can safely upgrade. Earlier legacy Lab or separately signed preview installations cannot be silently migrated; keep those user records. Explicitly test backup/export as currently supported, no promised importer.

## Pinned inputs

| item | SHA-256 |
|---|---|
| Exact earlier SessionStore.kt | `ba2f3ee00f876d817a5f90338c34b8bc0ab134e3d37f4e9369bcc755af1497d2` |
| Staged SessionStore.kt | `80de7e781c52a0418d5185ca483b16447b061c122d2e4fdedc4fc650497d2909` |
| Staged patch | `2f999a4fd4cf81663a78c47ea080a918aea2f76852681f36f42c830760efd426` |
| Changed-only overlay jar in tests | `843ea74b9250056d1c2e6240339d13ae44d95fc419bd2054b836847b21da2315` |
| Exact earlier linked resources | `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089` |

## Reproduce

`LedgerQA.java`, `run-native.sh`, `check-planner-migration.py` and both `legacy-ledger-v*.sql` files must be kept together, test-only. Run the narrow source gate with an explicit candidate checkout path before the native test. Configure the same environment variables as the [independent guard runtime harness](../qa-calm-loop/independent/README.md), with `PLATFORM_JAR` pointing to the exact compiled candidate classes and `PROPS` to their corresponding linked resource APK/manifest/assets. Run `run-native.sh`. The optional colon-delimited overlay classpath puts staged replacement classes before the previous complete class jar. For a previous v2 build set `QA_CONTRACT=previous` to skip v3-only migration assertions; the six earlier planner identity tests then intentionally fail. The tests manipulate only synthetic app-context databases, and cleanup/isolation occurs in those sandboxes.

Re-run the original `tests/run-session-storage-tests.sh` on the approved source (KOTLIN_CLI_JARS and JSON_JAR) and the full inherited suites before packaging. No raw logs or machine-local paths required.
