# Student Focus Round 06 — independently verified merged candidate

**Scope: source-only candidate, not a signed release.** This addendum reruns the actual integrated compiled app on JVM Android-framework shadows (Robolectric 4.15.1, API30 and API35) using disposable synthetic records. It is neither an emulator installation nor physical Vivo Y28 5G verification, and creates no actual system grants.

## Exact candidate identity

- Integrated production app.jar SHA-256 `16cc892d87530b77538d65e52818810a99f2299f60e1bb95afc1e1413f3d2790`.
- Linked resources APK SHA-256 `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089` (identical to earlier preview resources).
- Matching rule editor and optional protection metrics regressions previously reproduced against exact integrated Round05 app.jar `1b8a704e619614f15fd4611d975a49422cc5d48610b00703c5fc81197712a233`.
- Isolated Round06 correction and exact before/after evidence documented in the accompanying independent rule-recovery report.

## Exact final merged replays

| Scoped method/checkpoints | API30 | API35 |
|---|---:|---:|
| Intentional rule/recovery actions and known old/new stale callback comparators | 15 ordinary checks passed; 6 known hazards absent | 15 ordinary checks passed; 6 known hazards absent |
| Rule budget, denied Usage Access, consent, overlaps and civil/DST boundaries | 18/18 | 18/18 |
| Synthetic unreadable future rules database, optional metrics unavailable, independent study recovery/retention | 13/13 | 13/13 |
| Existing compact Today/Focus/Plan/Insights/History actual UI flow | 22/22 | 22/22 |
| JUnit method invocations | 4/4 | 4/4 |

Thus 136 ordinary checkpoint labels passed across both environments, in addition to the six targeted replay-hazard comparators per environment. These counts are fixture assertions/checkpoints, not unique devices, features or real-world probability.

No targeted stale condition reproduced on this exact merged build: duplicate dismissed Save, earlier replaced-editor Save, stale master-OFF reversal, old consumed OFF after deliberate ON, stale Pause reversal, cancelled Delete positive callback. Fresh intentional Save, later legitimate same-package rule, ON, Pause/Resume and targeted fresh Delete remain usable. These are retained View/Dialog callback replays, not evidence of timing on a real touchscreen.

The old actual Insights exception from a synthetic unwritable/unknown newer rules SQLite schema no longer occurs. The application says that interruption count/history and associated protection badge/retention state are unavailable rather than inventing zero; prior study history, study badges and independent timer survive. The untouched future-schema sentinel row and version are checked. No user database is used.

Explicit AppOps denial in the Android shadow proves the tested editor does not need a real grant to save a valid LIMIT rule, rejects invalid and unconfirmed input, and avoids unsupported active-protection claims. The overlapping overnight rule predicate was checked across spring DST gap, fall repeated hour and exact ending boundary. These are civil-time fixture calculations from actual stored rule objects, not long-running live schedule enforcement.

## Remaining limits

- No signed APK, upgrade, real phone, retail selective-screen classification, battery measurement or actual grant is covered by this addendum.
- No real user data, private paths, signing material or security circumvention are included.
- Fresh nested-modal hypothesis (parent editor callback beneath a still-showing time/day/preset/delete child) remains **untested** and outside this frozen Round06 scope; do not infer it failed or is repaired.
- Other independent merged safeguards have their own QA; this evidence is deliberately limited to the tested integration surfaces.

## Replay instructions

The supplied Java sources are the method fixture plus exact prior compact-flow helpers. Configure the offline pinned Robolectric 4.15.1 + JUnit runner against the exact merged compiled jar and its matching staged Android XML/resources/assets, Kotlin stdlib and SDK35 API jar, with official instrumented Android API30/API35 dependencies. Run each method separately via OneMethod and substitute the class SDK annotation to 30 or 35:

- `RuleRecoveryEdgesQA staleRapidControls`, `draftConsentAndCivilWindows`, `unreadableRuleStoreRecovery` with `-Dqa.fixed=true`.
- `FlowQA flows`.

The supplied sanitized output records the checkpoint labels and per-method results. Baseline comparator mode deliberately asserts old defects and must never be treated as a previous release pass.
