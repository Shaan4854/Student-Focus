# Round06 archive recovery — exact merged native regression verification

This addendum supersedes the isolated-overlay-only validation limit in the
source-only archive recovery report. The actual *merged* unsigned Android class
jar and linked resource APK were used for the tests. No replacement class
overlay was included in the test classpath.

## Exact tested inputs

- app.jar SHA-256:
  `16cc892d87530b77538d65e52818810a99f2299f60e1bb95afc1e1413f3d2790`
- resources.apk SHA-256:
  `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`
- merged SessionStore.kt SHA-256:
  `a824881a4d813f381539519397cba613082318747d54f8a98ec4acf7f58a194b`
- merged FocusPages.kt SHA-256:
  `0e0fa4ff6560df366417393c86844d7d78a87216d44ac43010365d69bbbb3b85`
- The merged FocusPages source differs from the isolated archive patch only by
  disjoint Insights/history optional-protection-data recovery. The finishExport
  body is byte-for-byte the same as the independently validated patch.
- ArchiveExportQA.java SHA-256:
  `a26c2c3fa22d2bbb5489a7e20b4a5208ef8f05cd4a83ba54993af91bf0863739`.
  This is the exact test source from the source-only recovery bundle. The
  inherited LedgerQA and v1/v2 fixtures remained unmodified; only the standard
  Java21 file-descriptor interceptor add-opens option was used in its runner.

## Result

| Suite / simulated platform | API30 | API35 | Combined |
|---|---:|---:|---:|
| Structural read and warning write fault | 8/8 | 8/8 | 16/16 |
| Normal archive and output failure | 19/19 | 19/19 | 38/38 |
| Readable malformed date recovery | 12/12 | 12/12 | 24/24 |
| Native archive transaction rollback and retry export | 9/9 | 9/9 | 18/18 |
| Inherited native ledger checks, including v1/v2 migrations | 89/89 | 89/89 | 178/178 |
| **Total scoped checks** | **137/137** | **137/137** | **274/274** |

Eight new and twelve inherited JUnit invocations: **20/20 passed**. Both shell
runners exited zero. Earlier independently reproduced malformed-date baseline
39/48 new checks per API remained the comparative reference; no new production
code changes after this merged rerun.

Actual native SQLite and synthetic registered ContentResolver OutputStreams
were exercised in host Android-shadow API30/API35, not a real Android OS
emulator or physical phone. No signed install, real user data, third-party
document provider, real picker UI, concurrent exports/process death, battery or
performance claims. The malformed persisted date was intentionally injected in
the fixture. Normal valid v2 archives retain the exact five fields; malformed
readable dates remain literal with an explicit warning extension. No JSON
restore/import function was added, and recovery of unreadable structural damage
is not claimed.
