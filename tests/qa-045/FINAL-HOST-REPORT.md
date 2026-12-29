# Student Focus 0.4.5 Lab RC — narrow successor host release gate

**Exact signed candidate:** `Student-Focus-Lab-RC-v0.4.5.apk`, 2,731,717 bytes, SHA-256 `fddef3fded39eaf5a6b17f49fe61238566a8d8f4418d8956f3d991f2aa6fe947`. Package `com.shaanguard.studyfocus.hardened.lab`, 0.4.5/code11, minSDK26/target35. Existing single verified Lab RC signer SHA-256 `64afe994d86b79267516fd67d2081ea531a6ab9895459c65d66c0eba274e2df6`; APK v2/v3. Frozen exact source ancestor 0.4.4 Source-QA SHA-256 `6fc3d01bc045a3209f96194d9011b1938f0921e14c696638fa38e7ab9bda8cec`. No user phone, APK install, GitHub publication, key disclosure or user data deletion by the integration team.

## Motivation and complete scoped changes

1. [Compact Focus setup correction](workstreams/focus-compact.md). On exact 0.4.4 native 640×960, density1.5/font1 AOSP captures, the initial visible Start button height in four After School/Pop Press Daylight/Midnight examples was 30.67dp; controls were fully reachable after actual scrolling (49.33dp). Move the same primary action directly after the timer gauge and before optional duration tools, preserving 49dp sizing/readout, mode, subject, presets/stepper and exact timing editor. Group optional duration controls GONE for Stopwatch. No new timer behavior. Prior geometry projection is **not** a post-patch runtime measure; very small/large-text screens may still need scroll.
2. [Optional local blocking diagnosis](workstreams/proof-reason.md). A reported real Vivo blocking issue motivated this explicit, test-only aid, not a diagnosed OEM cause or universal enforcement fix. Protection diagnostics → Start local test → Close → open one configured ordinary app from Home → return/Refresh → Stop and clear test. Stores only one nullable in-memory reason enum, opt-in off by default. No package identifiers or names in probe data, no accessibility text, timestamps, exceptions, history, persistence, network, polling, additional window query, permissions or background work. Service/consent/protection/rule or Usage Access changes clear; Stop clears immediately. Entry-only proof failure samples exclude ordinary leaving of a prior target; actual attach can replace an earlier reason. Last result is **not** current protection or proof of event delivery. Existing focused-window proof, eligibility/role exclusion, classifier, grant model, guard recovery and routes unchanged.

The integrated app diff is exactly four production files: FocusPages, MainActivity, GuardService, and new GuardDiagnosticProbe. 68 prior production files, all 47 prior manifest/resource/asset files, both SQLite schema sources, rules, audio assets and permissions byte-identical. All 106 archived prior test files retained. Both independent patches applied without fuzz/rejects. The four current files byte-match scope-owner isolated candidates. Independently stripped only diagnostic reject helper/labels and extra argument from new proof() to compare exact old byte string: identical. Ten safety methods (discover, eligible, onAccessibilityEvent, listenGranular, retryWindowOnce, invalidateUsage, forget, usage, pause, dismiss) identical. Existing locked source fingerprint changes limited to five deliberately instrumented lifecycle/proof methods; pin diagnostic overlay and lifecycle hooks for later regressions.

## Verification counts

| Suite | Result |
|---|---|
| Full named host Kotlin/actual-store suites | 33,739 named assertions pass across all prior and new runners (including the 64 probe assertions below; not double counted) |
| Probe exact pure logic | 64 assertions (off/on/capture/clear; static enum only) |
| Exact extracted proof | 17 deterministic window input cases / 142 assertions, same decisions with probe disabled, enabled, and non-entry capture; root/window recycling modeled. This is synthetic host proof input, not OS compositor testing. |
| Exact extracted event route | 26/26 existing deterministic routing/proof-gate fixture checks |
| Usage lifecycle | 6/6 with adapted test dependency, also 6/6 running same revised harness against 0.4.4. Existing extracted pause branch gained diagnostic context; test supplies default probeEntry=false and compiles actual probe source when available, no test removed or changed outcome. |
| Other independent oracles/fixtures | 600 elapsed-minute schedule oracles, exact DST time label, 105/105 granular fixtures |
| Python top-level | 88 pass / 1 explicitly skipped optional old strict theme-only comparison (89 total) |
| Actual store legacy regression | both manual future-clock deletion repros avoided, 2/2 pass |
| SQLite/PCM | all previous schema/counter, 75 concurrent aggregate, storage/transaction/grouping/reset/PCM, indexed query checks pass; no actual Android DB timing or battery claim |
| Independent source/audit harness | successor scope checker pass, original preservation unit 10 pass, test-only capture wrapper 8 pass, earlier 0.4.3 baseline preservation gate 20 checks, zero hard blockers and 7 reviewed scope flags |
| Final package | SDK35 native AAPT2/Kotlin/D8 build + alignment/signature verify pass; expected package/version and permission allowlist, protected components, zero admin policy, private Quiet receiver, 27 backup/transfer exclusions verified. ZIP CRC/no duplicate names, 12 exact assets + three exact WAV entries stored; no keys/artifact debris. |

No host assertion count is a count of real-device working features.

## Historical runtime and latest acceptance

[Prior exact 0.4.4 native evidence](PRIOR-044-RUNTIME.md) is separate: actual in-place migration, selected/unselected harmless fixture and recovery, Countdown strict/pause/force-stop/resume/save/readback, six themes × two appearances × Today/Focus, and observed initial CTA clipping. Prior evidence must not be substituted for current 0.4.5 runtime. At this host gate no successor native install/capture had been performed by this workstream. Separate work should verify exact installed digest, normal matching-signer 0.4.4→0.4.5 update without clear/uninstall, preserved synthetic settings/history/rules, all four prior clipping cases initial top scroll visibly >=48dp and still accessible duration controls, one Start with expected configuration, and optional diagnostic waiting/sample/Stop; confirm selected fixture and stock recovery only if consented on sterile emulator. Physical vivo Y28 Android15, real retail-app layouts, API35 Quiet behavior, full 200% typography/TalkBack, actual animation frame timing and battery remain unverified. No guarantee or percentage improvement.

Source-only reproducibility: use pinned tools in [BUILD](../../tools/BUILD.md), [suite commands](../RELIABILITY.md), [successor verifier](verify-successor.py) against explicitly supplied exact 0.4.4 archive, and [disposable native audit instructions](../qa-044/audit-probe/README.md). Legacy Source-QA ZIP is intentionally not bundled. Exact app package and source hashes checked separately. No normal Android downgrade guarantee, no reinstall/uninstall or data-clear workaround. Keep recovery/permissions voluntary and preserve previous matching-package data.

## Subsequent runtime evidence

The separate [final exact native runtime QA](EXACT-NATIVE-RUNTIME.md) records actual successful 0.4.4 and 0.4.5 emulator workflows, version-separated and with physical-device limitations. The signed APK and host gate identity did not change.
