# Bounded selective recovery candidate — Round04 checkpoint

## Cause independently narrowed
Exact baseline: [Round02 public source](https://github.com/Shaan4854/Student-Focus/tree/d1b4e98052f487a3a84862456f1e14e5e8e1f212), d1b4e98052f487a3a84862456f1e14e5e8e1f212. The previously configured app can be correctly recognized on an ordinary screen; a queued content/selected-item signal during navigation can encounter temporarily unavailable window proof. The fail-open path clears observation and content subscription, then runs exactly one 240ms discovery. If current root/proof is still unavailable, subsequent same-app content-only cues cannot reenter the target because granular listening is disabled. A later base window event restores discovery. This is an actual conditional code-path/liveness problem, not proof that it produced the physical Vivo failure.

## Narrow change
Keep the original 240ms discovery and proof byte-identical. Only a failed queued, granular same-target check can offer one additional memory-only opportunity for 800ms after that discovery. Arm only if active root metadata is absent or still exact old target, connection/consent/interactive state remains valid and eligibility is established. No arm for known different root, ordinary base-entry failure, successful recovery, failed eligibility or failed subscription. First exact target content/selection cue consumes the lease, rechecks current consent and lock state, and invokes the existing full proof gate without another scheduled recovery if proof fails. No new scan is performed on lease expiry. Unrelated package events never fetch nodes, root, eligibility or schedule work. No overlay is shown before current full-window proof. Normal departure, screen lock, lifecycle stop, consent/rule reload invoke existing forget() which clears lease and callbacks; monotonic deadline also rejects late queued events. No permanent subscription, added event type, raw event source/text or persistent data.

Preserve prior attached diagnostic result on inconclusive departure. Replace only a prior waiting/no-match reason with generic inconclusive recheck, not misleading classifier output. Require separate fresh per-screen samples in the user-facing caption.

## Actual matched host regression
- New matched source-extracted control-flow test: baseline 22/28, candidate 28/28. Four missed recovery combinations (root absent or present but proof unavailable × content-only or selection-only event), one stale diagnostic and one power-saver recovery fail baseline; all six pass candidate.
- 40/40 existing exact routing/proof-gate fixtures; 17/17 exact proof cases, 142 assertions; 14/14 guard wiring and 7/7 probe static contracts passed.
- One 2,000-event unrelated storm during recovery checked zero proof attempts/root reads/eligibility checks/queued work. Expiry added zero proof/root scans. Tests also include lock, consent revocation, rule removal, known departure, undelivered departure with stale cue, failed subscription and role checks, ambiguity and no rearm.
- Method/asset SHA-256, verified exact same bytes before and after:
  - proof block: 576f85bf4ecdf09fbf5df656244d44737f4500992999839825759f135c4a15bd
  - GranularClassifier.kt: 9c9c2c5cc3f4cd1928de279d5186deb459ded702f6f3f82dc1b53cafaed5b62b
  - guard_service.xml: 163cb95dc8ba575e79fbfed792bab49df01cdcd4120066099bc0005cf90e99ac
  - AndroidManifest.xml: 9401d87cbc4273545734f35324fb09c2022a7cad8e171d5e1bed8e0d743a4bd4

The new suite executes actual extracted production event routing, listenGranular, discover, enter, recovery scheduling, forget, inspect and the null-proof branch. Deterministic host Handler and supplied proof/classifier outcomes are synthetic. Existing exact proof suite uses synthetic Android-window stubs. This is **not** a full APK compile, Android OS/emulator/physical QA, real YouTube/Instagram/Facebook/Snapchat execution, or battery/latency measurement. No physical cause established. Do not merge/release until independent integration compilation and QA.

## Reproduction
From repository root, run `python3 tests/repro-selective-recovery.py . --kotlin /path/to/pinned/compiler/jars` (expected all pass candidate); run same script against the exact baseline checkout (expected 22 pass, 6 fail).
Run `python3 tests/repro-event-routing.py app/src/main/java/com/shaanguard/studyfocus/GuardService.kt --kotlin /path/to/pinned/compiler/jars`, `python3 tests/repro-guard-probe-proof.py --kotlin /path/to/pinned/compiler/jars`, and the two static wiring scripts.

## Separate physical-device samples (pending, voluntary)
Use one active relevant selective rule only; note actual app package/version, Android version/locale, orientation, full-screen state, Battery Saver, permissions/connection, schedule and whether the app is preinstalled. Start a fresh local diagnostic test for each trial: leave diagnostics, open configured app from Home, navigate to an **ordinary screen** OR the **dedicated short-video** surface, wait at least two seconds, and return. Record locally whether the interruption appeared and the one displayed reason. Perform several trials separately, including ordinary video/feed/chat/settings controls and normal→dedicated same-app transitions. Avoid personal content/account information and screenshots. Inconclusive, unsafe window or no confirmed later screen is not a verified classifier miss or evidence of current active protection. Stop/clear probe after recording; no raw accessibility content, no network or persistent probe history.

## Remaining limitations and decisions
The single bounded cue is deliberately not a polling/retry loop. A real UI remaining ambiguous past the lease, no eligible same-package event, missing exact classifier proof or blocked Android visibility may still fail open. Do not extend scanning or weaken proof merely to obtain apparent coverage. An extra cue may add one proof and bounded temporary subscription delivery, so actual battery cost remains unmeasured. Root owns integration, public push, versioning, APK and release approvals.
