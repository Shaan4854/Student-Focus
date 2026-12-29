# Round 07 merged planner/ledger verification

The independent planner repair, compact accessible navigation names and modal
changes were compiled together. The final executable tests used only the exact
integrated app.jar and its linked resources. No isolated class overlay, APK
install, or change to the integrated source tree. All three runners completed
successfully; no adaptation of the final isolated test fixture was necessary.

| Android-framework simulation | API 30 | API 35 |
|---|---:|---:|
| Newly added planner date recovery and UI checks | 34/34 | 34/34 |
| R6 archive and provider/error checks | 48/48 | 48/48 |
| R2 ledger, atomicity, historical migrations and failure controls | 89/89 | 89/89 |
| **Total** | **171/171** | **171/171** |

**342/342 scoped checks; 26/26 JUnit invocations.** The baseline failure was
independently reproduced on the exact R6 source as described in the companion
isolated QA report. In merged code, Plan can start a real stored 35-minute
Physics timer with a neighboring invalid exam day. No guessed date or extra
history is written. Explicit picker confirmation on a fresh row can repair
it; cancellation, a late dismissed callback and a stale changed-row callback
leave data alone. Missing exam-table case remains a truthful unavailability
state, while independent weekly UI stays reachable.

Exact SHA-256:
- Integrated app.jar: `78033649b023ec66f69b0ee36420c25b1259a9515f4ba898456bcc04564b5054`.
- Linked resources.apk: `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`.
- Integrated MainActivity.kt: `95830633a8291f4ea3357b710af68b4af78bddb9fc28e4bd7717277a6fdb31db`.
- SessionStore.kt: `aeddb019640dd0b2a2c9e6b2fdcf443e3a7718f0374a25133b91dbbee30d907a`.
- FocusPages.kt: `c6d777abf063da25ea9728e38f171f0517fcc710073cde98df0c6547ab30b19b`.
- New PlannerRecoveryQA.java: `6921c251967574bec37dc0ca9506d1e87e68dcf38af6a05b6c4f087f447f0561`.
- R6 ArchiveExportQA.java: `a26c2c3fa22d2bbb5489a7e20b4a5208ef8f05cd4a83ba54993af91bf0863739`.
- R2 LedgerQA.java: `f0d0e887ff998287d2211c3c62204056a33fe96677b30ea54ef1821458185d5f`.

These are actual Kotlin and Android Views under Robolectric 4.15.1 with native
SQLite/graphics and synthetic data, not a real operating-system installation,
Vivo, retail blocker, external provider, or battery test. No signed APK or
signer was created, and this report does not certify unrelated features.
See the companion test and runner for exact replay; JDK21 native inherited
ledger test used `--add-opens=java.base/java.io=ALL-UNNAMED`.
