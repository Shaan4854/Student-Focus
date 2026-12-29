# Student Focus | Round 04 final independent integrated host QA

**Source-only candidate. No new signed installable APK, device upgrade, retail-app verification or physical protection claim.**

## Exact frozen inputs
The corrected isolated compile's complete 81 production app/tools files were compared against the final integrated source; all file contents matched, zero differences. The only hardening production change relative to the provisional Round04 candidate is GuardService.kt. Build and tests were run on these specific inputs:
- Final GuardService.kt SHA-256: `31253c49c7c8ab2e8fe8bff3ad1fcd50179f7c1edb20b17ff0cca29105b410f0`
- Final compiled JVM app.jar SHA-256: `197dc417e0862bfb016b382bb6117cf14810156528820f99f35ff4e637610cd9`
- Linked Android resources SHA-256: `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`
- DEX SHA-256: `165048653266b055b8324b2c0dfcece26e98be4aba1381f396978e451bbf1dc4`

Pinned SDK35 AAPT2/K2JVM/D8, alignment, manifest-component/permission checks and ZIP integrity passed. The internal unsigned artifact deliberately does not verify as signed. It is not a user deliverable. The previous installed preview is unchanged.

Robolectric 4.15.1/JUnit4, verified official upstream dependency jars and Android11/API30 and Android15/API35 instrumented framework were reused from the preceding independent testing. Window lists/nodes, foreground metadata and app rules are synthetic. No real service binding, Android permission grant, account content, device state, signing key or physical installation was used.

## Final compiled independent results

| Relevant gate | API 30 | API 35 |
|---|---:|---:|
| Actual production focused-window proof and Android-framework classifier | 15/15 | 15/15 |
| Actual diagnostics UI plus production probe and missing-window proof | 17/17 | 17/17 |
| New direct compiled BASE event lease regression (two distinct event types per API) | 2/2 scenarios | 2/2 scenarios |

All eight JUnit/method invocations passed (two proof, two diagnostics, four lease-dispatch scenarios). Counts are checks in isolated synthetic fixtures, not independent phone trials.

### Matched provisional-to-hardened correction
The earlier provisional jar `6a66ecc4ee249e86c8a804c5955a5572a48eafe8c7fbccdcd8da25296e36b2f7` lost its existing lease after an unrelated window-state/list-change event with no known active root. This loss was reproduced using the actual compiled `GuardService.onAccessibilityEvent` in a simulated unbound-service fixture with a preseeded synthetic live lease, supported-browser package metadata and confirmed fixture predicates. Both BASE event types on **both** API30 and API35 lost the lease (four matched observations). Neither established a foreground claim or overlay.

The corrected exact compiled input retained the original half-open deadline under the same four ambiguous BASE events, with no claimed foreground or overlay. A subsequent single same-package content cue under still-unknown window circumstances consumed the lease; no new observed app, interruption view or recovery job survived. No lease extension or fake protection resulted. This direct compiled test isolates dispatch from an already-seeded temporary lease; it does not claim actual Android-created service connection, timer delivery or app eligibility on a retail device.

The separate adversarial source-extracted lease tests address late Handler callbacks, stale callback identity, expiry, known departure, signal consumption and unrelated-event load; this independent compiled suite complements them rather than pretending to prove all Android event delivery. The corrected implementation ties selective recovery to the original bounded elapsed window and leaves unknown proof fail-open.

### Diagnostic result is not current enforcement
The actual Settings diagnostic surface passed Start, Stop/clear and fresh-test behavior. It instructs users to start a fresh sample for each screen, visit it and wait two seconds before returning; explicitly states that the previous result may be for an earlier screen and is not live blocking status. Unknown focused-window proof returned no proof. A waiting/no-match result changed to generic inconclusive upon a selective recheck; an injected previous attachment remained historical, never a claim of the current screen. A disabled probe ignored later reasons; another explicit Start reset to waiting. The synthetic saved rule stayed unchanged.

No actual overlay attachment was rendered or counted by this diagnostics fixture. Privacy labels and reason-state behavior were checked; no private screen names, timestamps, contents or historical records were collected. Actual handset logging/privacy behavior remains a separate issue.

## Remaining proof gate
Verify the exact future signed build on expendable test data and voluntary permissions. Confirm a genuinely selected ordinary app/window, target short-form surface and ordinary video/feed/settings controls on the same current app version. Inconclusive windows and historical local samples are not evidence of current app interruption. Real Vivo Y28 5G Android15 service lifecycle, retail YouTube/Instagram/Facebook/Snapchat UI identifiers, window timing, device sleep/lock/after-reboot behavior, upgrade/migration and battery energy remain **unverified**. No claim of complete experimental-feature coverage or production readiness is supported.

## Reproduction
Replay sources are supplied beside this report. Existing AndroidProofQA and the new diagnostics and compiled lease fixtures were run against the precise jar/resources above using official verified Robolectric dependencies and the staged manifest. Configure JUnit classpath with the compiled app.jar, Kotlin stdlib, Android SDK35 jar and recovered dependency jars. Supply instrumented API30/API35 jars via `-Drobolectric.offline=true -Drobolectric.dependency.dir=...` and the staged Android test_config.properties for the actual manifest/resource APK. Use API30 and API35 annotation variants for DiagnosticSampleQA with the included CalmQA/OneMethod, and JUnitCore for AndroidProofQA/CompiledLeaseDispatchQA. For the intentional comparator set `-Dqa.lease.retained=false` against provisional R4; corrected input expects true. Only synthetic, disposable JVM data are manipulated.
