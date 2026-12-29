# Calm Today: source-only candidate, not a released APK

**Base:** commit `c968cbadc0a5543a463b69a200597a25ac82bd63`, Git tree `8d8e6aa0471acc4595f458877a675c35666768ab`. Version/build identity remains 0.4.5/code 11 for isolated QA comparison. No signing key was available or generated. Do not try to install the internal unsigned compile output or uninstall an existing app. No stable branch modification, phone configuration change, or migration is required to review this source.

## What changed

| When you want to… | Where it lives |
|---|---|
| Begin studying | Today shows the restored mode and time, one subject selector, then one filled **Start session**. Its accessible name includes the actual draft and subject. Pomodoro additionally shows rounds and break duration, so a single round is not confused with the whole session. |
| Reopen or resume | The same button opens the live session or resumes the paused session. Unknown timer state disables Start; **Check timer** opens recovery. A failed optional protection read does not disable a valid timer. |
| Change the duration or repeat a different last configuration | **Edit timer** → Focus, including presets, exact timing and mode. When last-started and current drafts actually differ, **Repeat last** describes and starts its own saved subject and configuration. |
| Look up an exam or suggested block | Plan → Exams. **Suggested study block** explains the actual upcoming exam and its explicitly saved minutes. **Use this setup** updates only the draft and opens Today, without starting. Stale plan or active timer changes are checked before applying. Hide it in the dialog and re-enable it in Settings → Study suggestions. |
| Check study progress | Insights → choose a day to see saved work time plus number of sessions. Weekly totals, history, and badges remain here. |
| Understand or fix blocking | Today shows one text-style **Protection** link using the actual reducer headline or **Unverified**. Tap it, or use Settings → Protection diagnostics. No permission prompt on Start. A saved rule is not a promise that it is currently blocking. |

## Decisions and alternatives

1. **One shared reading order for all six looks**, rather than redesigning/removing themes individually. Each keeps its existing type, materials, palette, shell and artwork; decorative art yields on narrow layouts or large fonts. No additional recurring animation.
2. **One strong action rather than a grid of presets**. A duration is shown once, not repeated in a slogan, hero caption and call to action. Exact meaning remains available to accessibility services. Subject selection is one line visually, with full accessible name and edit dialog; it cannot push the primary action down by dozens of lines.
3. **Destination-based disclosure instead of another “More” page.** Moving a feature preserves its actual behavior, including repeat-last being different from Start and persisted dismissal of suggestions.
4. **A quiet status link, not a full-width warning card or hidden protection state.** It leads to the original diagnostic, with no new permissions or enforcement behavior.
5. **Remove secondary queries, not just views.** Today no longer owns week totals, day counts, or plan reads. An explicitly opened subject picker can still use saved subjects from plans. The screens that display metrics query them on demand. No battery or startup improvement estimate was measured.
6. **No new package/signer/version, storage, service, permission, or publishing change.** This isolates a layout decision from an independently unresolved real-phone blocking issue.

## Verification boundaries

- Native Kotlin sources compiled with the project's pinned Kotlin 2.1.20 and SDK 35. Lab resources compiled/linked with AAPT2, app classes and stdlib processed by D8, ZIP aligned and CRC checked in an **unsigned internal compilation check only**.
- Packaged platform checker passed identity/version, min SDK 26 / target SDK 35, offline permission allowlist, protected components, no admin policies, private Quiet receiver, no widget polls and 27 explicit backup/transfer exclusions.
- Top-level host Python discovery: **90 discovered, 89 passed, 1 optional historical check skipped.** New assertions cover order, saved alternate configuration, suggestion dismissal/re-enable routing, failure states and relocation of queries. Host source checks are not a phone interaction test.
- Seven targeted Kotlin host suites passed: launch configuration and explicit suggestions (3,982 assertions), focus clock (8,908), protection state (1,062), theme validation (18), optional diagnostics (64), actual store entry points with synthetic clock and host SQLite (104), and finite motion/interruptions/scene queue (16,880). These are host checks, not physical-device verifications.
- An independent reviewer separately exercised the real Activity with Robolectric API 30 native graphics. At a simulated 360 × 600 dp viewport, all 6 themes × 2 appearances × 2 font scales (1× and linear 2×) had their primary action fully visible on initial layout. This is **JVM-hosted UI evidence**, not an emulator or Vivo test. System font scaling and lifecycle behavior on physical Android 15 can differ.
- No install, upgrade, physical Vivo Y28 5G test, physical battery/latency comparison, or TalkBack listening test of this source candidate. No claim to have fixed the previously reported phone-specific blocking problem.
- Baseline reports in `../qa-044/` and `../qa-045/` refer to their named signed releases. Do not credit their native screens or checks to this source candidate.

## Reproduce or discard

Apply the source diff to a clean checkout of the exact base, not to a different branch. The full source archive is an alternative to applying the diff. For source gates run `python3 -m unittest discover -s tests -p 'test_*.py'`; Kotlin suite entry points and pinned dependencies are documented in the baseline test/BUILD files. Signing an actual update requires the original controlled signer, an independently authorized release version, and full acceptance review. To discard, keep using the unchanged published baseline or delete only the unused isolated source copy; no phone action is required.
