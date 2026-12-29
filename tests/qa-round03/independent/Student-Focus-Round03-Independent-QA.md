# Student Focus | Round 03 independent merged-source QA

**Release boundary:** source-only candidate, not a phone update. Pinned exact compiled Android resources and Kotlin/JVM classes were independently exercised. No APK was signed, installed, published or treated as production-ready by this QA.

## Tested exact inputs
- Candidate JVM app.jar SHA-256: `a512b0e950da2afef8359c0e163e8f0d8b84d3a9999239d76facab8ebbf03f64`.
- Linked resources APK SHA-256: `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`.
- Kotlin 2.1.20 and Android SDK35 build inputs. A fresh restored Robolectric 4.15.1/JUnit 4.13.2 runtime used 36 official Maven Central/Google dependency jars verified against source checksums and ZIP CRC, including native runtime and extracted AndroidX AAR classes.
- Android 11/API30 instrumented jar SHA-256: `7f4accae465a47e75e7591877b98e71fb982a908cffc4ba4b3ca0319cb6a0a10`; Android15/API35: `33c2d7cc4186d4605269d5d411fa1818972c5b30a9f70bfbbd3d430b076af52f`. Device and permission APIs were simulated in the host. No handset data, stored personal app history, real grants, account access or network usage by the candidate.

## Regression gates on the integrated candidate

| Gate | Result |
|---|---|
| Audio lifecycle/controller | 56/56 assertions across simulated API30 and API35 (4/4 JUnit) |
| Actual FocusPage/slider and timer integration | 68/68 assertions across API30 and API35 (6/6 JUnit) |
| Rule editor and compare-and-set disable recovery | 4/4 JUnit scenarios across API30 and API35 |
| Quiet production port/receiver with explicitly mocked Android services | 55/55 checks |
| Prior Calm Today/Focus/Plan/Insights regression | 44/44 checkpoints (22/API) |
| Unknown-future-ledger and saved rule without permission | 4/4 separate negative tests (2/API) |
| New integrated MainActivity, Quiet ↔ timer ↔ Rules/Today | 22/22 checkpoints (11/API) |

### What those gates establish
- Optional audio is page-bound, not part of timer execution. Pending preparation and stale callbacks cannot restart media after pause, focus loss, detach, theme recreation or Activity destruction. A deliberate play action can resume where appropriate; no autoplay on return. Slider pending writes flush on release/collapse, detached callbacks no longer overwrite persistence. Focus UI can enter Pomodoro rest, save a natural finish with the correct work minutes and end sound independently. WAV asset headers/ranges were checked; these tests do not measure actual playback on a speaker or audio quality.
- A legacy unsupported saved creator/site rule could be turned off in the actual editor without changing its target or neighboring rule. Exact row compare-and-set applies only the intended enabled→disabled operation, with one revision update. Altered fields, stale row, absent row and already-disabled rule are rejected without mutation. The old-invalid target cannot be re-enabled through the ordinary save path. No new blocking authority, no forced permission, no persistent device-control behavior.
- Quiet notifications uses a deliberately separate, optional 25-minute target. The production port and receiver, driven by deterministic fake Android services, passed stale or lost-record alarms, token/ID ownership, duplicate-orphan ambiguity, access revocation, user deactivation and refusal to activate when returned Android policy/filter changes. Older SDK paths defer to native DND controls. Actual policy normalization, call delivery, expiry timing or OEM behavior are not established; native Android recovery remains essential.

- Full previous Calm dashboard flow was rerun on both API levels. Unknown v4 ledger remained unchanged with no false Start; saving a rule without a grant did not display active protection. New cross-feature test started a timer without notification or Accessibility permissions, opened and closed Quiet from Settings, verified older Android only offered its own DND controls and Android15 offered voluntary grant (not an active mode), checked existing notification filter and permission were unchanged, then checked existing rule and live timer identity persisted through Rules/Today/Focus.

These are assertion results in shared synthetic fixtures, not independent phone trials. The Quiet suite is a mocked-service production-port test, not a native Android callback test.

## Physical and release limitations
No new signed APK was produced or handed to the user. Actual Vivo Y28 5G / Android15 app blocking, selective retail-app layouts, notification-rule timing, real audio focus, device sleep/reboot, same-signer update retention, and battery energy remain unverified. An unsigned compile pass and host checks cannot establish those results.

The existing signed preview remains a distinct install track. This source candidate must not be described as a tested physical-device release or an in-place migration. Keep exports/normal user recovery available during future exact-signed disposable-device testing.
