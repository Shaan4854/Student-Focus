# Round 09 — don't read a recommendation as the current video's creator

Source-only candidate based on [Round 08](https://github.com/Shaan4854/Student-Focus/tree/1e00fea94fc3e27f57bc15c7dc08a0ac9197310c). Its 406 source paths, modes and Git blob hashes matched the Round 08 tree before modification. No competitor source, private traffic, retail account, screen capture or device data was used.

## Defect and fix

**Verified in the supplied evidence shape, not on a live phone.** Consider one active creator rule, a single valid foreground YouTube window, its Home tab explicitly selected, and a recommendation carrying a handle inside an owner-shaped container. No ordinary watch/player marker is present. A compact, non-scrollable or missing Home-feed marker is not proof of a dedicated Home or watch screen. Round 08 nevertheless read the handle and could flag the recommendation's creator under “Block listed creators” or “Study creators only.” Selecting almost any *other* listing tab already suppressed that read.

Round 09 adds Home to the same listing veto using the two booleans the traversal already computed. When a selected listing and owner-shaped card have no recognized watch/player evidence, it does not request the field value or infer a creator. No selection signals were added; no extra node, text, window or accessibility event is requested. Ordinary-watch owner controls with Home still selected, dedicated Shorts with independent owner evidence, Home-only with its separate corroborated feed, and the browser field path retain their prior decisions. Whole-app blocking, consent, permissions, storage, recovery, diagnostics and schedule logic are unchanged.

**Trade-off.** A real owner page that still reports a selected Home tab and omits recognized watch/player evidence also passes. This is intentional. A recognized native watch marker plus an owner label is still only a heuristic: it does not guarantee a correct live owner. No broader allow/block guarantee follows from this change.

## Matched checks

- Production Kotlin classifier against bounded synthetic node fixtures: **17/26 original to 26/26 candidate** desired results. Eight false creator-rule matches became no-match, and one otherwise-allowed card no longer exposed its handle to the classifier. All nine had a text read originally, none after the change. All fixtures ended with zero outstanding borrowed handles in the test shim. Three selected-Home + ordinary-watch checks retain deny, permit and restrict behavior; dedicated Shorts, Home-only, browser, disabled and hidden/offscreen/unselected controls are included.
- Compiled Android service's actual private window-proof function with Robolectric API 30 and API 35, authored windows/nodes: **8/13 original to 13/13 candidate on each API**. Includes offset, rail-shaped bounds as a geometry fixture, not an observed phone rotation. This proves the rule-ID decision reached through the production function, not overlay attachment or OS delivery. The baseline runner explicitly expects the old outcomes, recording them as mismatches against the desired outcomes.
- Replayed inherited Round 08 privacy/cleanup fixtures (8/8 with no unused handles or unexpected label reads) and its 14 scoped production decision scenarios plus Start/result/refresh/stop dialog flow on each of simulated API 30 and 35 (two JUnit methods per API).
- Source fingerprint: Round 08 classifier SHA-256 9d4c87c673d7d414fba0e27a1891a17a73a3c624a8c568f670cd82d11e3656c1; candidate a4130cf242b0ac690636c0965aee71b920c01dc79ca9c8710634b1a1781e2056. The theme-only regression file re-pins just this reviewed source. All other protected hashes are untouched.

## Integrated source regression and build

The full inherited host runner finished **36/36 gate groups**. The Python group was **103 passed, 11 optional skipped**: ten request the historical 0.4.4 preservation baseline, one requests a previous-source ZIP for a strict comparison; neither was supplied to that runner. The skips are not passes. Scoped inherited classifier fixture results: Pilot 36/36, Combined 29/29, FieldReads 22/22, browser field proof 18/18, window origin 46/46, study/browser 97/97, short-form proof 149/149. These overlap in scope and are not unique devices or on-phone feature percentages. See host-results.txt, optional-skips.txt, candidate.txt, round08.txt and the framework result files.

Full internal unsigned AAPT/Kotlin/D8/zipalign/manifest/CRC compilation passed; compile-results.txt records exact artifact hashes. No unsigned artifact is distributed and no signing key was created. Source-only diff: one production predicate, its reviewed source-hash pin, documentation, and fixtures/evidence. No new feature or version number.

## Reproduce

1. Set KOTLIN_CLI_JARS to the project's pinned compiler/stdlib directory. Run bash tests/qa-round09/run-selected-home-owner.sh /path/to/exact/R08 --expect-round08, then run the same script with /path/to/R09 --candidate. It compiles production Core.kt and GranularClassifier.kt against test-only Android node stubs.
2. Build each tree with FOCUS_TOOLCHAIN set to the pinned SDK35/Kotlin toolchain and bash tools/compile-only.sh /new/absolute/output for each tree. No signing or installation.
3. Run bash tests/qa-round09/run-framework.sh with FOCUS_QA_COMPILE_DIR pointing to the matching output, FOCUS_ROBO_QA_HOME to the offline API30/API35 Robolectric dependency directory, FOCUS_TOOLCHAIN to the pinned tools, and FOCUS_QA_OUTPUT_DIR to a fresh absolute directory. For the original set R09_BASELINE=true; for the candidate set it to false. This uses the pre-existing Android window/node fixture constructors and invokes only the R09 JUnit method.
4. For rollback, keep the existing signed installation. These are source evidence and QA data, not an upgrade, downgrade or user-data migration. Do not uninstall, clear data or install an unsigned archive.

## Still unverified

This round does not establish how any version of YouTube represents a recommendation or how often the input appears. No real app, emulator runtime, Vivo Y28/Android 15, energy, performance, battery, live overlay or upgrade claim. Unknown or inconsistent screens intentionally pass. Where field verification is possible, compare a fresh normal Home view with a dedicated watch page using only a reversible creator rule; record no raw labels or browsing history. Do not mix the separate Home rule into this comparison.
