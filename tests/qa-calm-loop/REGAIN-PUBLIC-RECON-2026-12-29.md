# Regain public behavior and Student Focus verification roadmap

Checked 29 December 2026. This is a clean-room comparison of advertised **behavior**, not proprietary code or a test of Regain's implementation. Regain's feature descriptions are marketing claims, not proof of universal operation or an exhaustive paid-feature list. Source baseline: Student Focus Calm Today `ddff9c2298e539df7809e2616d99f06c58c9ee6b`; compare its `FEATURE_MAP.md` and tests. Physical Vivo Y28 5G Android 15 remains unverified.

## Public sources checked

- [Regain official product page](https://www.regainapp.ai/): focus sessions, strict options, YouTube learning, site controls, rounds, groups, themes/sounds; core free and Pro additional strict and theme options.
- [Regain official Google Play listing](https://play.google.com/store/apps/details?id=ai.regainapp), showing update 29 Dec 2026: timer/stopwatch/Pomodoro, app quotas, short-form filtering across four apps, browser and channel study modes, site controls, protection, screen-time reports, calendar/schedules, groups and companion. Its Accessibility disclosure confirms the OS service is used for user-selected target apps. This is not a specification of hidden detection rules.
- [Android AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService): services can subscribe to selected events and retrieve authorized window evidence; node information can change or become stale.
- [Android restricted settings](https://support.google.com/android/answer/12623953): access to sensitive permissions is user-controlled, and downloaded-app grants can be limited by Android. Do not circumvent platform controls.

## Feature families and next verification work

| Public product behavior | Student Focus baseline | Next acceptance requirement / boundary |
|---|---|---|
| Whole-app restriction | Implemented, historic harmless-fixture runtime only | Actual target entry/exit, settings and emergency recovery, same app selected/all day, data on/off, service disconnect, OEM preinstalled eligible consumer packages |
| Quotas and timed windows | Implemented | Active app during deadline, midnight and clock change, overlapping rules, usage absent/revoked, 0/at/exceeded boundaries and daily reset |
| Focus timer and stopwatch | Implemented | Rapid repeated starts, pause/resume, work/rest transitions, active/paused upgrade and data preservation, lifecycle/reboot/clock anomalies |
| Short-form filtering | Experimental | Separate positive and negative controls for YouTube, Instagram, Facebook, Snapchat; ordinary video, search, messages, feed previews, crossfade, deep-link entry, locale/version variants |
| YouTube home | Experimental | Actual home selection and verified feed, preserve video/search, back/deep link, tabs and contradictions |
| Study channel selection | Experimental | Allowed and denied channels, exact visible identity and multilingual handle, ambiguous or missing evidence, preview and full player, no invented creator identification |
| Website restrictions and browser learning | Experimental | Trusted address bar vs deceptive page text, editable/hidden/redirect/tab/focus changes, exact and subdomain scope, URL normalization, supported browser versions |
| Automatic adult-site categorization | Missing | Separate opt-in local categorization design, provenance/updates and false-positive safety; manually selected domains remain usable. No universal blocking claim. |
| Strict focus and app-quota friction | Partial | User-controlled pauses, explicit emergency access and safe expiration; no irreversible trap, disabling stock settings or recovery |
| Removal friction | Implemented optional Device Admin | Explicit activation/deactivation on stock settings; no device owner or guaranteed uninstall prevention |
| Floating windows and split-screen enforcement | Deliberately excluded | Test fail-open recovery/noninterference with PiP, multi-window, keyboard, urgent system surfaces. Do not prevent normal device navigation. |
| Home screen restrictions | Deliberately excluded | Confirm normal Android launcher access and normal recovery in all tests. |
| Screen time reports and tag distribution | Partial/extended | Actual counters, daily/week aggregation, historical consistency, accessible data when Usage Access revoked. No invented totals. |
| Calendar and schedule planner | Implemented narrower scope | Edits/overlaps/day boundaries, schedule persistence and exact launch; current study slots start manually. |
| Pomodoro notification and sound | Implemented narrower/partial | Exact completed work vs rest, interrupted playback, volume, quiet expiration, Android 15 DND isolation and user opt-in. |
| Themes | Six selectable | Matched 12 theme/appearance layouts, 200% fonts, recovery, startup and reduced motion; physical time/energy not inferred. |
| Companion, consistency rewards | Narrow local version | Real progress only, no invented metrics or manipulative streaks. |
| Study groups/online leaderboard, desktop sync | Excluded from original offline-first privacy scope | Treat as separate decisions if requested. No accounts, server/data sync or cloud permissions in offline preview. |

Additional evidence: a December 22, 2026 public Play review describes missed preview and direct-link YouTube cases, and the developer acknowledges these gaps as needing attention. This is anecdotal, not verified retail testing or a technical account of how Regain works. Add preview/autoplay and external link entry as acceptance paths, not shortcuts or claims of perfection. Another December 27 review reports inconsistent study totals and heating; developer response acknowledges concerns. Use the reports to prioritize data integrity and physical energy trials, not generalize them to all devices.

## Verification levels

- Source-confirmed: behavior read from code, not runtime proof.
- Synthetic fixture: deterministic positive/negative UI trees and event sequences, not a live retail layout.
- Native host/emulator: exact artifact, API/viewport and actions explicitly stated, not a physical handset.
- Physical retail: consenting test phone, exact OS/app version, rule, expected/observed action, no screen content logging, repeated ordinary non-target controls. This is required to claim compatibility for a tested combination, not for all versions.

Do not report 100% feature parity or 100% reliability across uncontrolled third-party UIs. Repeat meaningful tests and fix reproductions. Measure physical battery on matching runs before claiming savings.
