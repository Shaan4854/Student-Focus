# Student Focus 0.4.2 Lab RC — focus controls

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
