# Student Focus 0.4.5 Lab RC — compact setup and optional local diagnostic

## 0.4.5 limited changes

Only the Focus ready layout and optional privacy-bounded diagnostic change production sources. Existing package/signer and data schemas preserved; no new privileges, scheduling, polling, network or persistent diagnostic recording. One explicit in-memory enum for a configured entry/attached interruption, separate from actual protection state, discarded with Stop/clear or safety-relevant policy changes. Window proof predicates, classification and fail-open recovery are unchanged. The compact Focus layout correction is based on actual prior 0.4.4 native clipping, not a blanket 200% text/device guarantee. See [exact candidate host report](tests/qa-045/FINAL-HOST-REPORT.md) for results and [scope decisions](tests/qa-045/workstreams/). 0.4.4 and 0.4.3 sections below are historical.

## 0.4.4 implementation and evidence

This is a candidate of the existing offline Lab RC: version 0.4.4/code 10, same package and verified candidate signer. No storage schema migration or new permissions. Original assets, rules/filters and voluntary recovery retained. Scope and tradeoffs from five independently developed patches plus baseline QA are documented in [workstreams](tests/qa-044/workstreams/) and [acceptance](tests/qa-044/BASELINE-AND-ACCEPTANCE.md). Prior 0.4.3 claims below are historical, never transferred to 0.4.4 without testing.

- Critical foundation: monotonic timer with exact-ID/sequence actions, atomic archive and retry-safe receipts, visible-only 60s checkpoint plus phase/lifecycle events, persisted last actual start. Both local retention windows require shared conservative clock evidence per dataset. Bootstrap with legacy rows rejects unproved large initial future dates; a frozen initial data ceiling prevents newly wrong-dated rows lifting it. Ambiguous retention is explicitly deferred, and manual export/delete/reset remains possible. The offline clock cannot be independently verified; a genuine long dormant/off-device gap may defer expiry. No new background wake or per-frame database write.
- Protection reporting: explicit permission and connectivity, rule-generation matching, evidence-sensitive ready/current verified intervention, separate settings/Usage/Quiet/Admin, native stock App info shortcut and clear OEM/retail caveats. Saved or scheduled rules alone cannot prove protection; critical recovery remains immediate.
- Visual/UI: persistent shell, event-driven local updates, finite motion, policy-controlled detail and haptics, original six artworks and themes. Dashboard/Focus/Insights, plan/template editing and accessible control layouts improved without redesigning the Android OS.
- No actual phone battery percentage, no unsupported feature parity and no stable release promise. Baseline Android11 evidence is distinct from new candidate host checks and direct runtime verification. See QA report for exact generated identity and test counts.


Starting input: the frozen exported Student-Focus-v0.4.2-Source-QA.zip, SHA-256 `61567d631ae1e9547f5d3eda299c81442f23f70891813452724b987c007a9edc`. All five reviewed isolated QA proposals were applied with zero patch fuzz to a fresh source checkout.

## What changed

- Usage budget evidence: check current optional Usage Access at active limit evaluation, invalidate caches for pauses and unproved intervals, guard against old async results, and timestamp samples at query completion. Android usage records remain estimates.
- Selective blocking: require native label inside the recognized owner/toolbar rectangle, veto overlapping ordinary watch/message/search surfaces, reject focused opaque WebViews, and require a recognized Home-feed candidate before intervention. Unknown layouts pass. No new scraping, permissions, logs, or data storage.
- Timer controls: modal confirmations and direct Resume must match the originally displayed timer start and session revision. An interrupted audio volume change commits its last actual value when the page hides, without duplicate writes from repeated hide or stale gesture-end callbacks.
- Quiet status: only use effective activation data from Android's user-managed modes implementation; legacy condition-only results remain unverified. No changes to DND activation, stop, expiry, policy, recovery metadata, or permissions.
- Schedule editor and dashboard: format wall-clock times directly so spring-forward gaps do not change civil-time labels.
- Package: existing `com.shaanguard.studyfocus.hardened.lab`, version 0.4.3/code 9, same verified Lab RC signing certificate. No separate package needed. All resource assets and database schemas preserved.

## Decisions and trade-offs

| Decision | Alternative considered | Reason |
|---|---|---|
| Permission and interval evidence checked for active limit rules | Extend a stale grant or estimate through suspension | Fail open when OS evidence is uncertain; accept possible undercounting during query or pause. No polling. |
| Stricter native rectangle/feed/overlap predicates | More permissive ID-only content matching | Reduce unwanted interventions and private label reads; unsupported real layouts may now fail open. |
| Session identity + revision on modal actions | Apply generic Pause/End to whatever timer is active | A stale dialog must not stop another session; immediate recovery remains available for the current one. |
| Coalesce volume during a gesture and flush once on hide or release | Commit continuously | Preserve the final intended value without periodic disk writes or autoplay. |
| Unknown Quiet status on legacy condition API | Infer global or effective DND from stale raw condition | Respect user overrides and report uncertainty; leave explicit Stop available. |
| Format LocalTime without attaching today's date | Resolve arbitrary civil time through today's zone | Correct labels on daylight-saving dates without changing schedule enforcement. |

Coverage remains 7 implemented, 3 partial, 4 experimental, 1 open, and 3 deliberately excluded feature families. Prior runtime evidence belongs only to its exact APK. See tests/feature-acceptance-matrix.md and tests/RELIABILITY.md for verification and pending scope.

---

## Previous 0.4.2 release (historical)
Starting input: the delivered 0.4.1 source archive, SHA-256 c8fd73c660ec1b9dcf6308911f041c07162f21d1ae78fc4b39c749e125968541. Prior selective-blocking fixes are retained. This is an independently designed Android app, not a claim of full Regain parity.

## What changed

- Strict focus is a default-off preference for active, unpaused study work. Ordinary app-protection pause requests can have a ten-second reflection followed by explicit confirmation. Keep studying cancels; Home and an immediate emergency pause remain available. Timer pause/end has the same voluntary reflection when Strict focus is active (independent old timer reflection still works). On phase/session/foreground changes, stale callbacks cannot apply their pause to a later session.
- Focus sounds are original non-musical, locally decoded rain, pink noise and brown noise audio. Selection and in-app volume persist; playback is manual and foreground-page-only, cancellable during async prepare, and stopped on page activity/visibility/focus loss. No audio capture, foreground service, music catalog, or Internet.
- Quiet notifications on Android 15 and later creates only an explicitly requested app-owned priority DND rule after the user grants optional notification-policy access. It allows calls, alarms, media/system sounds, priority channels, reminders and events, and permitted contacts/conversations by its own policy; other Android modes may apply. It targets 25 minutes with a best-effort inexact non-wakeup expiry. Force stop, reboot or idle may postpone or cancel expiry, so Stop and Android Modes are always available. On Android 8–14, it only opens the native DND controls and timer. It never reads/dismisses notification contents, changes global DND rules, reactivates a user-disabled mode or changes phone UI. Safe reset attempts verified removal of only its own mode and retains independent recovery metadata on failure.
- Lab RC 0.4.2 retains the install ID and verified local signer of 0.4.1 (version code 8; old code 7). Android permits an in-place update on that matching variant. It cannot update the earlier .lab/ .themes/ original packages. No public release or repository push.

## Decisions not specified by the user

| Decision | Alternative considered | Reason |
|---|---|---|
| Voluntary active-work reflection plus immediate escape | Irreversible strict lock or blocked recovery | User controls interruption and system access; no device-admin escalation. |
| App-owned priority DND on API35+ | Write global interruption state or request NotificationListenerService | Other modes remain untouched; no private notification content. Earlier versions retain system UI; no unsafe compatibility workaround. |
| Inexact 25-minute Quiet target and explicit stop | Exact wakeup or permanent foreground service | Low background work and no extra exact-alarm access; acknowledge delay. |
| Local three-sound playback and per-app volume | Streaming music or background service | Offline architecture, controllable playback, no unlicensed audio or network. |
| Retain signer and package ID | Issue another signed side-by-side build | Enables normal Android update of matching 0.4.1 without deliberately replacing older tracks. |

## Verification

See tests/feature-acceptance-matrix.md for all 18 families and acceptance cases; independent tests are runnable with pinned Kotlin/SDK. 7 implemented families, 3 strengthened partial families, 4 experimental selective-blocking families, 1 open and 3 deliberately excluded. Counts describe feature scope, not passing live-app behavior. No percentage of real-world battery improvement or universal reliability is established. The stricter notification feature is API35+ and separate from handset-level tests. The source archive includes tests and all original artwork; private keys, user data and compiled third-party apps are excluded.
