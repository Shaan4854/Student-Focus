# Calm Preview reliability loop — round 01 (29 Dec 2026)

**Scope:** independently signed preview, not a Lab RC update. Package `com.shaanguard.studyfocus.calm.preview.lab`, version `0.4.5-calm.2` / code 2. APK SHA-256 `d01f4a5ae27cc6f2014742c862a4065c0a2b9b4308b14c54092d86c8793fbab0`, 2,731,723 bytes. The original matching Lab RC key was unavailable; keep its app and data. Read [installation and recovery](../../tools/CALM-PREVIEW.md). The test signer is distinct; no private key or APK is in this source.

## Changes, measured evidence and limitations

1. **Exact preloaded consumer eligibility**: verified ordinary user UID and role/essential exclusions, adding five explicitly supported consumer packages to the preloaded allowlist, not allowing arbitrary system packages. 224/254 baseline → 254/254 candidate synthetic metadata checks. A specific Vivo cause was not confirmed.
2. **Bounded event routes**: selected-item events share the existing coalesced queue, and a lone PiP exit may rediscover a proven full-screen target. 32/34 baseline → 34/34 route fixtures. Foreground proof 17 cases/142 assertions. No polling, new permissions, broad scroll/text subscription, or changes to safe recovery.
3. **Short-form proof**: reject contradictory feed/viewer states, require narrow exact known YouTube player and corroborating nav geometry for landscape. 143/149 → 149/149 matched controlled synthetic tests. Unknown retail trees still pass open.
4. **Study and website rules**: reject ambiguous recommendation owners; validate entries before compare; bounded exact Devanagari handle support and safe normalization; parse only the proven URL authority; Firefox requires bounded native domain marking, which may be absent on real versions. 59/97 → 97/97 matched fixtures. Invalid saved allowlists were already rejected by service reload; direct classifier defense-in-depth is not a proven end-user failure.
5. **Integration defect found after merging**: qualified landscape viewer proof was not consistently applied to creator rules. Normalize viewer evidence first and reject conflicting regular watch or selected navigation. The independent cross-family suite, deliberately expanded during review, passed 299/299 after this correction. The first .2 provisional binary was held back and rebuilt; only corrected exact final APK was distributed.
6. **Diagnostics**: add bounded local reason for content subscription unavailable or current selective screen unmatched. No screen content/history logging; record one reason, user clears. No claim that service is always connected or all screens recognizable.

All 27 inherited/targeted host gate groups completed: Python discovery (90 passes, one optional historical skip), SQL/storage/PCM/query, 16 Kotlin runners, existing granular fixtures (105), short form (149), study/browser (97), usage lifecycle (6), event routing (34), proof (142 assertions), eligibility (254). Source-only tests include deterministic synthetic inputs. An additional exact final source confirmation was performed for changed classifier inputs. The independent review performed 2,924 source assertions plus 299 integration assertions, and 15/15 compiled platform shadow checks at each API 30 and 35. These counts overlap in behavior and are not a compatibility percentage.

Final exact signed build and DEX/resource bytes verified. Separate compiled Android 11 Activity/SQLite tests passed 22 flow checkpoints and two negative controls; 10 browser/span checks on each simulated API 30 and 35 passed. Real AOSP 11 software emulator failed to complete stock boot (network stack failure before app install), then ordinary self-recovery also stalled; emulator stopped. No installation, physical device, retail social/browser UI, physical battery or .1-to-.2 live migration claim. All four granular feature families remain experimental.

- [Public Regain recon](REGAIN-PUBLIC-RECON-2026-12-29.md)
- [Physical Vivo pilot and service failure matrix](SERVICE-LIFECYCLE.md)
- [Independent 26-scenario test map](independent/TEST-MAP.md) and [results](independent/RESULTS.md)
- [Separate APK and runtime audit](release/RELEASE-QA.md)
- [Package identity and install risks](PACKAGING-MATRIX.md)
- [Short-form matrix](../short-form-proof/TEST-MATRIX.md), [study/browser matrix](../experimental-retry/STUDY-BROWSER-MATRIX.md)

No change to persistent app schema, native theme assets, old package or original signing identity. User can start a timer without optional protection and retain normal Android Settings and emergency recovery. Continue to test real normal/selected app routes with one guard enabled and local diagnostics only; no raw UI tree, private channel history or browsing data needed.
