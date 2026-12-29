# Independent Round04 bounded selective recovery review

Scope: source-extracted control flow from exact provisional Round04 GuardService SHA-256 `56c5840ff9bd63eef08066c627934ae2d6bbc834f722e2f71d1426e27ec843e2`, based on Round03 e2f90e2071343c9ee30dc41a0d14988159264103. This is not an installed service, retail social app or physical-device result.

## Independent findings and decisions

- **Reproduced liveness defect:** during the established 800ms temporary same-target cue lease, no app is currently observed. A system-tagged BASE event in three routing categories (window-state, windows-changed unknown flags, focused-only windows-changed) may arrive while the active root metadata also returns null. Existing discover called enter(null), which cleared the only leased cue without a known departure. A subsequent legitimate target cue with strong dedicated-screen proof was ignored. This is six paired assertion failures for one shared failure mode. The callback order is synthetic and plausible; physical frequency and user's exact cause remain unverified. It is a missed-interruption/liveness problem, not proof of a false interruption.
- **Deadline clarity:** the original lease measured 800ms from the delayed discovery's actual execution; a late handler could create a fresh lease arbitrarily after the original proof-loss event. Use an absolute 1,040ms elapsed window from scheduling the original 240ms retry, only for the extra selective recovery. Overdue selective retry neither scans nor arms a new lease; if delayed but still within the window, the lease gets only the remaining time. Legacy ordinary BASE/whole-app single retry still does its existing discovery, with no new lease. This is a deliberate tightening of the prior lease policy, not a claim that current-window proof failed.
- **Obsolete callbacks:** injecting old Runnable objects after a same-package replacement could clear the new work/lease. Actual serialized single-thread Handler cancellation controls already pass, so these are synthetic defense-in-depth tests, not an observed Android scheduling race. Add identity guards for current retry/expiry to make discarded callbacks harmless, and clear state if a callback cannot actually be posted.

## Narrow approved patch

`lease-hardening.patch` changes only GuardService discovery/recovery routing. On BASE paths already consulting active-root package metadata, if it is null and a valid, unexpired, exact configured cue lease exists, retain the same callback and deadline. This performs only the root read the existing route already required, no second proof or timer, no extension. Non-null root retains normal discovery/proof; known different actual foreground clears lease. Explicit configured BASE events and a known same-target root whose subsequent full-window proof fails still use the ordinary entry + bounded normal retry path: the prior cue may be consumed. This conservative residual is intentional instead of adding more scans, preserving stale proof, or complex lease plumbing. Real root-null recovery still may miss if no fresh same-target cue arrives within the original window.

The extra selective retry and cue share one original elapsed deadline; no polling, new event type, extra permission, persistence, content read, audio/DND or device-admin change. An expiry callback performs no discovery. Forget on lock, consent, rule reload and genuine departure still clears callbacks/lease; allowed/interactive rechecked before admission, currently active rule/window proof checked by the unchanged evaluate path. Rule reload and preference callback method fingerprints remain unchanged. Current single focused full-window proof and classifier matching remain mandatory; no broader screen recognition.

## Executed evidence

Original 20 new independent source-flow cases: 10/20 passed, 10 asserted mismatches (six paired null-root liveness, two deliberate expired-window deadline tightening, two injected obsolete callbacks). After adding one legacy-late BASE-positive control, the exact provisional baseline rerun was **11/21** and the final staged suite **21/21**. Its inherited previous 28 cases are excluded from this independent count. Positive paired controls: known Settings departure, late exact deadline, host Handler removed-old-job path, consent/lock and null event, ordinary screen stays open, foreign foreground cannot show, 2,000 same-target events after consumed failed cue do not schedule a renewal. Inherited exact selective suite 28/28, existing event route/proof gate 40/40, and exact strong-window proof 17 cases / 142 assertions passed in separate runs; this is not an exhaustive device matrix.

Static guard and probe-wiring checks passed 14/14 and 7/7. The changed policy method pin is just the exact onAccessibilityEvent method, previous `57600202b37bb5c1eac4e5ccd3e93d23b9074c4e9cb0301afd33f3025733e1fc`, staged `9ce20c670c5e3df642b0eb36854b916b573b7ab76c4ff78a329e170f39e0f853`, provided by `theme-policy-pin.patch`. Every other pinned method in GuardService remains identical. Exact strong current-window proof section byte-identical, SHA-256 `576f85bf4ecdf09fbf5df656244d44737f4500992999839825759f135c4a15bd`. GranularClassifier, XML, permissions, other components unchanged.

## Reproduce

Place `repro-bounded-lease.py` under test tree. It imports the already-approved `tests/repro-selective-recovery.py` extractor and runs only the additional cases. Run:

    python3 repro-bounded-lease.py /path/to/Student-Focus --kotlin /path/to/pinned/kotlin-jars

Optional `--harness` points to the exact prior extractor from another source checkout. The source fixture uses real production methods extracted into a model with authored clock, queue, event, eligibility and proof outcomes; not a running Android service. Temporary files are isolated. Baseline expected nonzero exit; candidate expected all pass. Before release compile and independently test the exact merged APK-equivalent class path as usual. If guard method pins conflict with other approved edits, revalidate them individually; never blindly refresh all hashes.

## Fingerprints
Patch SHA-256: `840e7313416cc0255538c41aab4c0645650b65dacbbc8250c830c04e412a2849`.
Staged GuardService SHA-256: `31253c49c7c8ab2e8fe8bff3ad1fcd50179f7c1edb20b17ff0cca29105b410f0`.

Energy: bounded queued work and no renewal demonstrated in host fixtures; no mWh/wakeups/latency/battery measurement claimed. A real OEM may expose different timing or missing events. Actual Vivo Y28 Android 15 and retail app positive/ordinary-negative acceptance remains pending. No device installation, signing, third-party content, or public action performed for this isolated patch.
