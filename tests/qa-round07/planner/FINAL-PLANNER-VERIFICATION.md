# Round 07 final exact snapshot — planner and persisted data regression

The parent requested an independent final retest after one additional
MainActivity modal-owner cleanup. SessionStore.kt, FocusPages.kt, and the
linked resources retained their previous exact SHA-256. This run used the
final compiled app.jar and linked resources, with no class overlay, test
adaptation, or integrated source modifications.

| Actual Views and native SQLite under Robolectric 4.15.1 | API 30 | API 35 |
|---|---:|---:|
| Planner date recovery and UI checks | 34/34 | 34/34 |
| R6 archive and provider/error checks | 48/48 | 48/48 |
| R2 ledger, atomicity, historical migrations and failure controls | 89/89 | 89/89 |
| Total | 171/171 | 171/171 |

**342/342 scoped checks; 26/26 JUnit invocations.** All three stdout
logs, including each individual assertion, match the earlier integrated
snapshot exactly except for measured execution times. This was a separate
fresh run against the final artifact, not re-labeling the earlier result.
No real operating system, physical Vivo device, retail application,
battery test, production upgrade, or signed release assurance follows.

Valid plan entries remain usable beside malformed dates; raw invalid rows
are preserved for explicit user-controlled correction. Cancelled and stale
callbacks do not write. Structural database failures remain visible and
weekly UI remains reachable. Archive and legacy ledger behavior is unchanged.

Exact SHA-256:
- Final app.jar: `dc43404a962f16e5c69cadb77fc5d22b1e723bc7af7db8f28921dece6f4dab48`.
- Linked resources.apk: `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`.
- Final MainActivity.kt: `76a0ce71c6ec50d64964ffd6bac7243d9bf608199bce0d6b0db746e5761a0af7`.
- SessionStore.kt: `aeddb019640dd0b2a2c9e6b2fdcf443e3a7718f0374a25133b91dbbee30d907a`.
- FocusPages.kt: `c6d777abf063da25ea9728e38f171f0517fcc710073cde98df0c6547ab30b19b`.
- PlannerRecoveryQA.java: `6921c251967574bec37dc0ca9506d1e87e68dcf38af6a05b6c4f087f447f0561`.
- ArchiveExportQA.java: `a26c2c3fa22d2bbb5489a7e20b4a5208ef8f05cd4a83ba54993af91bf0863739`.
- LedgerQA.java: `f0d0e887ff998287d2211c3c62204056a33fe96677b30ea54ef1821458185d5f`.

The accompanying independent planner-recovery ZIP contains the source patch,
fixture, portable runner and original baseline-reproduction evidence. The
current addendum supplies new execution logs tied to the final exact snapshot.
