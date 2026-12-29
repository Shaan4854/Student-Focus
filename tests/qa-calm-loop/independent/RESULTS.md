# Independent experimental blocking QA

**Scope:** Source-level classifier, rule logic and Android API shadow tests. This is not a blanket “experimental features work” result: production screen availability, Accessibility connection on the actual phone, on-device interception and false-positive rates are separate.

## What failed, what changed

| Independent test | Earlier result | Corrected candidate result |
|---|---|---|
| Dominant YouTube Home feed plus dominant dedicated Shorts marker in the same transition, Shorts alone or with Home, siblings in either order | 4/4 ambiguous states incorrectly returned a clip hit. | All four now fail open; unambiguous dedicated-player fixture still hits. |
| Authored feed with a valid blocked handle attached to an owner-shaped recommendation | An opted-in creator label could be read and treated as the currently viewed creator. | Known listing/contradictory player evidence suppresses creator evaluation. Home may independently match if proven. |
| Malformed allowlist passed directly to classifier, with/without other rows | Could behave like deny-all or needlessly read, **but previous GuardService rule loading already filtered invalid records**. Not shown to be a user-visible bug. | Invalid rows ignored even if the component is called directly; a valid independent explicit deny/allow still operates. |
| Known narrow landscape viewer/creator with a selected destination; repeat with regular watch or second selected destination, compare against full-width | During integration, one branch still used the original full-width evidence: narrow genuine owner was lost; ambiguous combinations could pick an owner on a transition. | The same qualified viewer proof now drives both the conditional short-form and the creator-rule decision; contradictory destinations do not read the owner. |
| Firefox's native read-only label contains text that looks like a domain | The previous code accepted even undecorated domain-shaped text (which could be a displayed search query). | Candidate requires the bounded host spans; if Android strips formatting, the site may not be blocked. This is a deliberate safe limitation. |
| Exact NFC Devanagari handles | Older grammar was ASCII-only; a Hindi handle was unsupported even with valid owner proof. | Candidate supports its specified Devanagari subset. Mixed scripts and unknown forms don't silently resolve to a different handle. |

## Measured host evidence

- **Original source fixture suite, seed 415029 (prior contract): 2,920/2,924**, with four equivalent Home/Shorts ambiguity failures. **Candidate seed 490131: 2,924/2,924 passed**; all three source files hashed before and after both final runs matched. The candidate tests intentionally change three Firefox/plain-label outcomes and four locale/handle outcomes; do not interpret them as seven additional independently discovered defects.
- **Final candidate cross-feature suite: 299/299**. 26 scoped owner / mixed-screen conditions (including swapped order); 201 landscape geometry/nav cases (offset window, height, aspect, off-center, selected/missing/duplicate tabs); 72 malformed/mixed configuration and field-privacy guards. Both positive and negative cases included.
- Earlier source's own separate suites independently rerun: 105 content fixtures across four suites; 26 event-routing cases; 17 window-proof cases (142 assertions); six daily-usage lifecycle cases; 600 clock/elapsed-minute oracles across ten zones. Most preexisting tests are not statistically independent. Do **not** sum all loop iterations as “devices,” “real sessions” or a compatibility percentage.
- **Prior compiled classes**: SHA-256 `1f25b0da9278a8709681af50b68158cd79d1f5e422e4afd88adc1ebb8f3b0e85`. On Robolectric API 30 and 35, all 12 compiled-service proof/classifier vectors on each passed under the *previous* contract (including the previous Firefox/plain-label behavior). No actual service bind, overlay attachment, phone power consumption or retail runs took place in this independent suite.

- **Final release-compiled JVM integration: 15/15 on Robolectric API 30 and 15/15 on API 35.** In each simulated runtime, 12 checks traversed compiled GuardService window-proof → classifier logic, including a real Android `SpannableString` with two domain-marking spans, undecorated Firefox URL-shaped search text, ordinary watch, native toolbar/page distinction, and safe IME/PiP/multi-window failure. The other three directly exercised the compiled classifier with Android Node/Rect objects for a genuine narrow viewer+owner, contradictory regular watch, and contradictory selected destinations. These are not Android emulator/device breadth claims. The packaged class input SHA-256 was `2cb6441f39cd878cc2302a55848bcb87f3192ad3c8c7b761d12af2bec9f400ff`; matching linked resource APK SHA-256 `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`. Independently verified both before/after tests and source hash prior to run.

## Exact source fingerprints (SHA-256)

| Production input | Candidate |
|---|---|
| Core.kt | `0418b59e5fbbede2813e4aecfbb9a5d942b3f1c6e6db18e0b87ddc5263956ab2` |
| GranularClassifier.kt | `9c9c2c5cc3f4cd1928de279d5186deb459ded702f6f3f82dc1b53cafaed5b62b` |
| GuardService.kt | `26f992978f478d51d835ec36ccdfb39ed4b2e8352e3155dc09b59ecaedea824b` |

## Unverified on a physical phone

No independent result from a Vivo Y28 5G on Android 15, a currently installed public YouTube/Instagram/Facebook/Snapchat/Chrome/Firefox/Edge version, OEM sleep/rebind, app cloning, post-reboot grants, on-screen overlay appearance, measured energy, or whole day usage. See [the 26-family test map](TEST-MAP.md) for how to distinguish a permissions/service problem from ambiguous third-party UI in a three-minute pilot, validate ordinary search/video/DM/Settings recovery, and measure false positives and misses separately. Simulated development tests cannot replace that pilot.
