# Student Focus | Round 05 independent accessibility/layout review

**Source-only visual candidate. No signed APK or physical-device result.** All screenshots are actual native Android View renders in a JVM Android-framework simulation, not mockups, handheld screen recordings or Vivo screenshots.

## Exact candidate and scope
Compared the previous integrated Round04 layout source with an isolated final adaptive patch. Only `MainActivity.kt` and `FocusPages.kt` change; the patch is suitable for disjoint integration with other reviewed areas. No storage, rules engine, protection permission, Quiet or audio behavior change.

- Prior compiled app.jar SHA-256: `197dc417e0862bfb016b382bb6117cf14810156528820f99f35ff4e637610cd9`.
- Final layout candidate compiled app.jar SHA-256: `d1c7ac0ac098b6e2bcf446ea03d598e81822062e1bb0b9d9428c6ea0eb796029`.
- Compiled resources remain byte-identical: `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`.
- Adaptive patch SHA-256: `59aa46da0aaf3a1be8d352f67c1e91bb5ea2de6d0c771ac08a46119c7e63dac8`.
- Actual pinned AAPT2/K2JVM/D8, manifest permissions/component checks, alignment and ZIP integrity passed. The candidate is unsigned and was not installed.

Robolectric 4.15.1 native graphics Android11/API30 and Android15/API35. Fixed 320dp × 533dp mdpi Activity viewport and constrained dialog viewport, configured Android font scale 200% with one representative 100% baseline per API. Six themes each API, alternating Daylight/Midnight so all six appear in both modes across the two APIs. Each check used only synthetic app labels, study subjects, records and rule data. No actual OS permission, handset, account, private study history or device admin operation.

## Actual defects found
Large requested text remained readable by Android's logical text layout but visually broke whole words:
- Rules heading sometimes split into “Rule” / “s.” due to the badge consuming its horizontal row.
- Settings heading could split into three lines with a monospace display face at this size.
- 24px nav labels measured larger than their 62–63px slots: Today 66px, Focus 65px, Insights 85px. They broke into “Toda”/“y”, “Focu”/“s”, “Insig”/“hts” on both APIs. Tabs remained clickable, but this was a real readability and scanability defect.
- Weekly grid's fixed 4+3 columns split Mon/Wed in the API30 200% viewport.
- History's single-line “Exact subject (optional)” hint measured 336px at API30 against 228px available (API35 295px vs 228px) and clipped visually.

## Minimal responsive correction
- Keep original full tab label whenever the regular and selected faces both fit. If not, prefer measured whole-word visual alternatives such as Now / Rules / Time / Plan / Stats; full original accessible labels, selected-state semantics, navigation and all five positions remain unchanged. No font-size reduction or overriding system scale.
- Stack the small page badge above the full-width heading only when necessary at larger text. If even the full-width single word cannot fit in a wide monospace theme face, a naturally condensed heading face at the same requested SP/weight is used instead.
- Compute real page/panel ancestor padding before choosing the weekday grid density; retain 4+3 when it fits, otherwise use sufficient wider rows. All seven days remain chronological and actionable with their existing labels, selected state and accessible descriptions.
- For the narrow large-text history field only, shorten the visible hint to “Exact subject”, while preserving its full “Exact subject (optional)” accessible description. Default blank subject continues to show all saved records.

No font-size reduction, no hidden tabs, no new app features or changed permission semantics. Normal font-scale behavior remains unchanged in the tested representative 100% case; matched Rules screenshots at normal scale are **pixel-identical** on both simulated APIs.

## Matched results

| Test | Prior API30 | Corrected API30 | Prior API35 | Corrected API35 |
|---|---:|---:|---:|---:|
| Whole-word visual layout issues (105 probes per API) | 47 | 0 | 26 | 0 |
| Structural/semantic checkpoints (180 per API) | 180/180 | 180/180 | 180/180 | 180/180 |

The 105 visual probes include 5 displayed tab labels, 2 page headings, 7 weekday labels and the History hint in each of seven configs (six at 200%, one at 100%). Structural checks establish all five navigation targets at least 48dp and visible with full accessible names, all seven chronological weekday targets at least 48dp, selected-date state, exact configured scales, and retained optional History semantic/default-all state. They are not independent phone trials.

## Wider secondary-screen regression on corrected candidate

| Scope | API30 | API35 |
|---|---:|---:|
| Populated Rules/editor, Plan/weekly, History, Settings/diagnostics | 540/540 | 540/540 |
| Empty baseline/large text cases | 138/138 | 138/138 |
| Failed reachability checks / clipping warnings / undersized target warnings | 0 | 0 |

The populated fixture uses 16 synthetic rules (long app label, page 2), an upcoming long-subject exam, two weekly blocks and 14 synthetic history rows (page 2). The empty cases verify real empty messaging and creation/recovery entry points. The fixture scrolled to and measured the actual modeled rectangle of critical controls, intersected against the measured outer bitmap and ScrollView viewport; every feasibly full-height control was reachable after scroll. Tall cards larger than the viewport can be viewed progressively. Long labels remain available; native editor/drawer actions are reachable. Add-rule/preset entry, History filter controls and diagnostic recovery links were measured and scroll-reached without granting anything. The long rule editor and new exam/weekly dialogs were actually opened and cancelled, History pagination acted on the synthetic rows, and Settings/diagnostics were opened and closed. No real grant or delete action performed. The earlier first-pass fixture looked for the literal “Device Admin” instead of its existing dynamic “Device Admin · Off or unverified” label; the corrected prefix lookup passed. No production change was needed for that fixture mismatch.

Combined corrected secondary checks: **1,356/1,356**. Counts describe shared synthetic UI checkpoints and are not performance/compatibility percentages. Actual host screenshots and matched paired contact sheets accompany this report; images were visually inspected and the original screenshots are included.

## Explicit residual limitations
This verifies actual JVM native view layout and synthetic interaction within the modeled viewport, not TalkBack speech, native accessibility service, keyboard interaction under a physical IME, landscape, arbitrary locales/widths, OEM window/insets, all font conversions or true Vivo Y28 5G / Android15. At large type, scrolling is expected; whole-word and target checks do not guarantee every page state remains visible without scrolling. No physical power, frame-timing or battery claims. No Android app update/installation, signing or data migration performed.

The isolated candidate must be merged with other reviewed Round05 patches, recompiled and rechecked before any signed delivery. Do not infer other patches' correctness from these visual gates.

## Replay
The ZIP includes exact production patch, two new harness sources plus their existing UI helpers, sanitized logs, and actual bitmaps. Use the original and final compiled jar/linked resources, staged manifest and resources, Kotlin stdlib, SDK35, Robolectric 4.15.1/JUnit 4.13.2 dependency jars and API30/API35 instrumented jars. Run the two class variants with `@Config(sdk=30)` and `@Config(sdk=35)`, at offline mode. Execute `OneMethod AdaptiveCaptionQA matched` with `-Dqa.adaptive=false` for baseline and true for candidate, and `OneMethod SecondaryAccessibilityQA largePopulated` / `emptyBaseline` for the wider pass. The replay files contain only synthetic fixture data.
