# Student Focus — simplified Today (unreleased source candidate)

> **Round 11 source candidate:** A voluntary 5- or 15-minute protection pause now follows elapsed time instead of ending early or lasting hours when the calendar clock changes. [Evidence, reboot/migration limits and rollback](tests/qa-round11/ROUND-11.md). Includes the [Round 10 YouTube Home geometry change](tests/qa-round10/ROUND-10.md). No signed update; keep your existing installation and data.

> **Round 09 source-only: avoid treating a YouTube Home recommendation as the current video owner.** An explicitly selected listing with no recognized watch/player surface stays open rather than applying creator rules to a card. [Matched regression and remaining limitations](tests/qa-round09/ROUND-09.md). No signed update; keep your existing installation and data.

> **Round 08 source-only: clearer selective-blocking evidence.** Reports incomplete structural samples separately from a generic no-match, without changing enforcement. See [Round 08 diagnostic QA](tests/qa-round08/diagnostic/REPORT.md). No installable update; preserve the existing signed app and its data.

> **Round 07 source-only: compact accessible tab names, safe legacy exam recovery and nested rule editor ownership.** See [Round 07 QA](tests/qa-round07/ROUND-07.md). Keep the existing signed Calm Preview .2 installed; this candidate is not an update APK. Physical Vivo testing and forward same-signer migration remain pending.

> **Round 06 source-only: signing is intentionally disabled in this branch. Do not run historical signed build instructions below; use the internal compile-only QA path.** See [compile-only and forward recovery gate](tools/SOURCE-ONLY-QA.md).

> **Round 05 source-only candidate:** optional permission recovery, large-text layout and bounded rendering-resource fixes. Inherits proposed ledger schema v3. No signed update, no release version change; keep the installed signed Calm Preview .2 and its data. Physical migration and Vivo/retail-app enforcement still pending. See tests/qa-round05/ROUND-05.md.

> **Round 04 source-only reliability candidate:** adds narrowly bounded same-app selective recovery and honest per-screen diagnostic sampling to Round 03. Still experimental and unsigned; do not install or publish under the earlier signed `.2` version. See tests/qa-round04/ROUND-04.md. Physical Vivo / data upgrade remains pending.

> **Round 03 source-only reliability candidate.** Includes the Round 02 proposed ledger v3 and additional tested Quiet recovery, audio lifecycle and legacy-rule release changes. This is not the signed `.2` APK. No new release keys or version were generated; no physical migration or handset permission/enforcement test. Keep the existing install and data. See `tests/qa-round03/ROUND-03.md`.

> **Round 02 — source-only candidate.** This branch includes a proposed ledger v3 migration and is not the signed Calm Preview `.2` delivered earlier. APK version metadata is intentionally unchanged for internal unsigned compile comparisons. Do not use this branch to publish or install an update until a new approved release version and physical upgrade/retention validation. Continue using the signed `.2` branch/binary, or retain older Lab separately. No destructive downgrade or uninstall workaround.


**Not an installable update.** This working copy changes Today, Focus setup, Plan, and Insights relative to the verified 0.4.5 Lab RC. The version, signing policy, and original release files are unchanged. The release instructions and runtime evidence below describe the earlier signed release, not testing on a physical phone of these new screens. See the [candidate decisions, feature map, and verification boundaries](tests/calm-dashboard/CANDIDATE.md).

## Baseline: Android test release 0.4.5 · Study Experience Lab RC

A genuinely native, independently written Kotlin app for studying with fewer distractions. It is not Regain, does not access Regain accounts or entitlements, and contains no Regain source, UI, branding or assets.

## Lab preview

See the [feature inventory, tradeoffs and remaining work](FEATURE_MAP.md). The previously released offline Lab RC APK had no Internet permission. This source candidate cannot sign a successor; use tools/compile-only.sh for QA only. It uses the same install ID com.shaanguard.studyfocus.hardened.lab and signer as 0.4.1, 0.4.2, 0.4.3 and 0.4.4; eligible upgrades preserve Android app data. It does not replace the older 0.4.0 Lab, Themes or original app. Lab starts in Paper Skies. Change the design in Settings → Choose a visual theme. Daylight and Midnight are independent of the design. Choose High Quality, Balanced or Light Rendering; system saver/low RAM can reduce detail. Reduce Motion and haptic feedback are independent preferences.

## Install and start
- Intended platform: Android 8.0+ (API 26); built against SDK 35. See QA report for actually tested OS/device versions.
- The APK is locally test-signed, not a Play Store release or an assertion of publisher identity. Install only if you trust the file. If Android prevents installing or granting restricted access, do not weaken Play Protect or bypass a managed phone's policies.
- Install **Student Focus Lab RC** directly over a matching 0.4.1, 0.4.2, 0.4.3 or 0.4.4 Lab RC if already installed; other Student Focus releases are separate and must not be uninstalled. Preview data and permissions are separate. To avoid two overlays on the same target app, enable protection in only the installation you are actively using; testing the new theme does not require granting either app any permissions. The original 0.2.x signing key was not recovered. This in-place update applies only to matching 0.4.1/0.4.2/0.4.3/0.4.4 Lab RC installs.
- Open Student Focus Lab RC; the three timer modes and subject planner work without any privileged access.
- Rules → Add an app rule → choose a personal app, then Block, daily Limit, Opening Delay, schedule or focus-only gate. The optional Shorts detector is an experimental opt-in, not validated across real YouTube versions. Unsupported granular behavior is not presented as guaranteed protection.
- Settings → Set up app protection → read the disclosure and agree → Android Accessibility settings → voluntarily enable Student Focus. Return to see the live consent and connection state. Rules are not active when consent, service, or protection is off.
- To enable per-app use estimates/daily budgets, separately open Usage Access from Settings. Android usage records can be incomplete; without enough evidence the app does not guess.
- Strict focus is optional and adds a deliberate ten-second reflection before voluntary pause/end during active study; immediate stop and emergency pause stay available.
- Quiet notifications on Android 15+ requires separate optional DND policy access and explicit Quiet now action; it creates only its own temporary priority rule, targeting 25 minutes, and allows calls, alarms and selected priority/system channels. The inexact alarm may be delayed or canceled. Use Stop or Android Modes anytime. Android 8–14 uses native DND settings. No notification contents are read.
- Optional Device Admin: read its stock activation dialog and enable if you want an extra uninstall confirmation step. It does not keep Accessibility permanently enabled, prevent force-stop, or prevent you from disabling it. No wipe, password, screen lock or device-owner policy is requested. Deactivate in the app or Android's Device admin apps screen before ordinary uninstall.
- A block is a scoped, revocable intervention on a selected app window. The normal launcher, Settings, phone and system recovery stay available. On uncertainty the intervention clears. To stop right away, pause through the intervention or switch protection off in the app; revoke Android special access whenever you want. Do not rely on this app for mandatory supervision or security enforcement.
- Local history is stored on the device. Insights exports timer records, exam plans and weekly slots via Android's document picker. Export location is your choice; Android's own usage database is separate. Reset local study data does not erase Android usage history or remove its grants. It attempts to remove the app-owned Quiet rule first; if removal cannot be verified, recovery metadata is retained and the user is directed to Android Modes. No accounts, cloud sync, telemetry, online groups or ads. In non-Lab variants Internet permission is used only for the optional GitHub release-metadata checker; automatic checks are off unless explicitly enabled. Updates open the public release page for your manual review and Android-managed installation. No background APK downloads or silent installation.

## Changes in 0.4.5 — limited validated scope, release candidate

- Start now sits directly below the Focus setup timer and ahead of the optional duration tools for all six themes. Exact 0.4.4 AOSP compact-viewport captures showed four After School/Pop Press Daylight/Midnight Start buttons had only 30.67dp visible; this order change keeps full-sized controls and the same timer logic. Actual 0.4.5 layout confirmation is a separate runtime task; short screens, large text and restored scroll may still require scrolling.
- Protection diagnostics includes an entirely optional local blocking test. Explicitly start, close diagnostics, open **one configured ordinary app** from Home, then return and Refresh. It records a single in-memory reason enum only, no app identity, timestamps, screen text/content, history, logs, disk, network or extra polling. Stop and clear the test afterwards; rule/protection/consent changes and service restart clear it automatically. This is the last test result, not current protection or proof of event delivery. Existing fail-open window matching, voluntary permissions and immediate recovery remain unchanged. This is **not** a proven vivo/Funtouch repair.

Existing 0.4.4 features and limits below remain; no storage migration, new permission or altered protection decision is introduced. See [0.4.5 QA](tests/qa-045/FINAL-HOST-REPORT.md); prior 0.4.4 results are historical, not evidence for the new APK. For both versions no physical battery result or universal blocking guarantee.

## Changes in 0.4.4 — release candidate, not a stable/OEM guarantee

- Preserve the six original themes and artwork with a persistent native navigation shell, one-tap Start and current session recovery, actual last-started plan, explicit local suggestions (can be switched off/dismissed), and directly accessible protection diagnostics. Never show an enabled rule as proof of enforcement.
- Native finite motion follows user actions (not idle screens), cancels obsolete gestures, honors Reduce Motion, Android animator settings, saver and Light Rendering. Motion is not required to operate the timer, guard or recovery. Coalesced bounded artwork decoding uses existing memory limits.
- Active timer gains immediate controls, optional minimal view, meaningful phase/receipt feedback, and exact persisted session ID + revision commits. The last-started plan reflects actual committed starts. Same-boot elapsed time remains monotonic. On unknown reboot, archive only known checkpoint work; no invented powered-off study.
- Existing visible focus tick may checkpoint at most once per 60 seconds of advancing work, plus lifecycle/phase checkpoints. A crash can lose uncheckpointed time; hidden intervals and interrupted OS scheduling are not recoverable by guessing. No new hidden timer or background poll.
- Local 365-day study and 90-day intervention expiry now defer when wall/elapsed/date/boot evidence is inconsistent or legacy bootstrap dates are untrustworthy. Existing old records are not deleted solely because device date jumps. Offline clock trust has limits: long unobserved gaps can defer expiry and temporarily retain older rows. Explicit export/delete/reset remain available. Device-wall dates/timestamps can differ after a clock change; saved work remains monotonic.
- Editable boundary presets, existing-row exam and weekly plan editing, overlap warning with voluntary Save anyway, and filterable history / actual result counts. Saved sessions aren't falsely linked to individual plan slots.
- Local protection status now separates Android service selection from bound-list and local connection evidence, loaded rules, schedule/ready/active intervention, paused and unavailable/experimental states. Wrong-package window events must still satisfy existing focused-window proof: a limited routing correction addresses six reproducible host cases, not a verified Vivo repair. Optional stock App info shortcut helps review OEM settings without overriding Android permissions.

**Testing scope:** see [0.4.4 acceptance and preservation](tests/qa-044/BASELINE-AND-ACCEPTANCE.md), [HARDENING](HARDENING.md), and candidate-specific final QA records. Host and emulator results do not establish actual Vivo/Funtouch behavior, retail-app filtering, API35 Quiet or physical-frame/battery performance. No performance percentage or universal feature guarantee.

**Recovery / rollback:** turn protection off or revoke optional special access in Android Settings without losing timer data. Export records before updating if desired (export is a readable copy, not automatic restore). Ordinary Android downgrades are not promised; do not uninstall or clear data to force an older APK. Keep the existing package/signer and seek a forward-fixed build if this candidate is unsuitable. Uninstalling removes local app data.

## Changes in 0.4.3
- Daily budget estimates now discard stale samples after global pauses, permission loss or window-evidence invalidation. Query processing time is not counted on top of historical usage.
- Selective content filters require more convincing visible native controls. Ambiguous browser labels, focused opaque WebViews, overlapping ordinary surfaces and unrelated scroll lists fail open. This strengthens negative controls, but can miss unsupported layouts; retail-app compatibility remains experimental.
- Pausing, resuming or ending a timer from an old dialog is rejected if its session or state changed. An interrupted volume drag preserves its final actual value. Playback remains explicitly started and foreground-only.
- Quiet status is reported as unverified if Android cannot confirm effective activation of the owned rule. A user-disabled rule is never reactivated by a status check.
- Schedule labels show the configured civil time even on daylight-saving gap dates. No rule time or stored records are rewritten.

See HARDENING.md and tests/feature-acceptance-matrix.md for release-specific evidence. Exact 0.4.3 passed 12 bounded Android 11 AOSP runtime scenarios (including upgrade and six theme pairs) plus final safety; retail apps, API35 Quiet operation, physical hardware and energy remain unverified. The actual feature families remain distinct from scenario counts.

## Included
Native Today, Rules, Focus, Plan, Insights and Settings; six individually selectable native visual themes (Little Orbit, Paper Skies, Koi, Signal, After School, Pop Press), independent Daylight/Midnight mode, real milestone feedback; countdown, Pomodoro, stopwatch; exam goals and manually started weekly timetable; per-app schedules, limits and opening delays; user-controlled protection and revocable admin; local study ledger and actual intervention count; optional local rain, pink noise and brown noise with independent sound volume while viewing Focus; system-added widget/Quick Settings shortcut (open Focus, not automatic scheduling). No notification-listener access or study-timer completion alarm; Quiet mode uses optional DND policy access on Android 15+ and one inexact expiry alarm. Original artwork and non-musical ambient sounds are bundled locally; the generation tools and PCM validation are included.

## Deliberately not claimed as working
Instagram/Facebook Reels, Snapchat Spotlight, YouTube Home, Shorts and creator rules, and selected browser site lists are experimental. They rely on unverified control IDs and may not work in your version or locale. A site or creator rule needs a separate acknowledgement to compare a visible non-editing address label or channel handle locally. Only the configured list is stored. Unknown screens are allowed. Timers that finish while the app and guard are inactive reconcile on reopen; there is no persistent exact-time background alarm. Budget usage is an estimate from OS events, not exact attention. Force-stop, user revocation, OEM process restrictions, screen lock, unsupported multi-window and very fast transitions can reduce protection. No actual battery reduction percentage established.

## Rebuild
See tools/BUILD.md and tools/dependencies.lock.json for pinned build instructions. The public source tree includes independent Kotlin source, resource tree and synthetic test fixtures; it excludes private keys, passwords, user records, previous APKs and raw device logs. A different signing key cannot update an existing install. Keep the original app if you need its data. The default Lab RC retains the exact ID and signing identity of the previous matching RC; other install tracks remain separate and do not migrate data. A future preview update still requires the same preview signing key. All runtime claims in a release-specific QA report are limited to the devices actually tested.


## Source and asset notices
The source is an independently written app for its owner. No additional redistribution license is granted by this document. Third-party components and notices are identified in app/src/main/assets/licenses. The packaged Kotlin standard library is licensed under Apache-2.0; the app uses original native drawings and offline illustrations and the rain ambience is synthesized locally by tools/make-rain.py. Android system fonts are obtained from the device; no third-party font binaries are included.

## Final bounded runtime verification
See [exact native runtime QA and remaining acceptance scope](tests/qa-045/EXACT-NATIVE-RUNTIME.md). Exact 0.4.5 passed normal same-signer update, four matched compact Focus cases, configured timer launch and user-controlled proof diagnostic on disposable AOSP Android 11. The real vivo Android15 issue, retail layouts, full nonlinear 200% accessibility, performance and battery have not been confirmed.

## Install the independently packaged Calm Preview

The Calm Today layout has a separate, offline `Student Focus Calm Preview` install track. It does **not** replace Lab RC or inherit its local data and settings. See [preview identity, build and verification](tools/CALM-PREVIEW.md). No matching Lab RC private key was available for this build.
