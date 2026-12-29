# Student Focus 0.4.5 Lab RC • Feature map and implementation decisions

This inventory is carried forward from 0.4.0. The 0.4.1 changes improved selective blocking accuracy and recovery. 0.4.2 expands strict reflection, notification Quiet mode, and foreground audio; 0.4.3 hardens usage evidence, selective proof, timer dialog identity, volume persistence and quiet status. All four granular families still remain experimental until consenting physical-device tests establish compatibility. 0.4.4 adds native study-first interaction and diagnostics, conservative retention clock, scoped timer commits, editable plans/templates, and adaptive motion; 0.4.5 moves Focus Start above optional duration controls and adds an opt-in, in-memory single-reason local blocking test. The family scope labels remain unchanged. See HARDENING.md and tests/qa-044/BASELINE-AND-ACCEPTANCE.md for changed behavior and measured scope.

## Calm Preview experimental retry

The separate `0.4.5-calm.2` preview preserves the feature families below. It adds bounded selected-item and PiP-exit routing, narrowly eligible preinstalled consumer packages, conservative conflicting feed/viewer handling and corroborated landscape Shorts, plus exact Hindi handle support, recommendation-owner rejection, stricter field rule validation and Firefox display-provenance checks. The latter may reduce coverage when a browser exposes an unmarked address label. None of these changes establish retail or physical Vivo compatibility; all four granular families remain experimental. See `tests/qa-calm-loop/` for documented test boundaries, `tests/short-form-proof/` and `tests/experimental-retry/` for classifier cases, and `tools/CALM-PREVIEW.md` for the separate install ID.

## What this comparison can establish

The starting point is Student Focus commit e381aae on main. The reference is the Android package ai.regainapp 80.4.2264 supplied for this comparison, plus the [public product page](https://www.regainapp.ai/) and [Play listing](https://play.google.com/store/apps/details?id=ai.regainapp). I inspected manifest declarations and resource names, not a signed-in paid account. No reference APK, third-party code, media, backend keys or entitlement logic is distributed here.

There are 46 premium ad or promo title keys in this build. Several are duplicates across promotions. Six numbered app-blocking slides have generic labels. A resource can describe a retired feature or an experiment. A premium mention indicates how a feature was promoted, **not proof of the current free/paid boundary**. No purchase is required in Student Focus. This is a feature-family inventory, not a claim of complete behavioral parity.

**Reading the tables** • Existing means present in the starting source. New indicates code in this branch. Partial covers a narrower behavior. Experimental means live compatibility is unconfirmed. Open indicates missing work. Excluded records a deliberate product or safety boundary.

## Premium promotion inventory

| Reference surface | Student Focus coverage | Where and limitations |
|---|---|---|
| App block and six numbered slides | Existing | Rules → Add an app rule. One selected eligible app per rule. No assertion that the six slide numbers represent six distinct controls. |
| Unlimited app limits | Existing | Multiple rules without a paid quota. Daily 1–1,440 minutes per app. Android Usage Access is separate. Unknown usage cannot exhaust a budget; revoked access on a new evaluation or a global pause discards cached evidence. |
| Unlimited schedules | Existing | Multiple weekday masks and overnight windows without a paywall. The selected start day owns the overnight tail. New pagination at 15 rules per page. |
| Strict mode, strict limits, strict short-video and website blocks | Partial | User-selected windows and focus gates apply to each mode. Optional active-work Strict focus gives app-rule pause reflection, with immediate emergency escape. Strict Focus also adds reflection to pausing or ending active study timers; independent timer reflection remains optional. No irreversible lock, PIN trap or disabled recovery. |
| Shorts and Reels bundle, standalone Shorts | Experimental | YouTube player IDs and on-screen size check. New candidate signatures for Instagram and Facebook Reels and Snapchat Spotlight. Structural evidence only. |
| YouTube home | Experimental, new | Requires a recognized selected home tab and recognized centered Home feed, with contradictory visible watch or search excluded. Does not suppress normal player controls. |
| Distracting channels and YouTube study mode | Experimental, new | Comma-separated exact @handles for deny or study lists. Requires a visible, non-editable, unique recognized handle fully inside a recognized owner container. No search restriction or video classification. |
| Website block, distracting sites and browser study mode | Experimental, new | Exact domains and subdomains, optional allow lists. Candidate Chrome, Edge and Firefox native address labels must lie in the trusted toolbar geometry. Focused opaque WebViews fail open without page inspection. No VPN, DNS redirect or browser history. Hidden or editable address bars pass. |
| Adult-content filter | Open | A user can enter individual domains. No automatic categorization or curated database. |
| Blocking notifications, including first-time promotion | Partial | Android 15+ optionally controls only an app-owned priority Quiet mode after explicit policy access. Android 8–14 uses native Android settings. No message capture, per-app filtering, notification inbox or dismissal. |
| Block floating windows and split screen | Excluded | The guard clears for ambiguous windows, PiP, keyboard or split screen. It never changes Android multi-window behavior. |
| Block launcher or phone home | Excluded | Home is always available. No kiosk, replacement launcher or navigation blocking. |
| Uninstall protection | Existing | Optional Android Device Admin receiver, zero requested policies, explicit removal in app or Android. No device ownership, lock, reset or password privilege. |
| Pomodoro | Existing | Work, breaks, rounds, pause, resume and completion. Break time excluded from work totals and focus-only blocking. |
| Study stats | Extended | Last seven days, daily selection, today / rolling 7 days / month-to-date top 10 subjects, streak, weekly intervention counts, paged journal and export. |
| Premium themes | Extended | Five native directions with ten original day/night illustrations. Little Orbit remains available. No subscription. |
| Focus music | Partial | Original offline rain, pink noise, and brown noise with individual volume and foreground-only playback. No music catalog or background audio service. |
| Focus on PC | Excluded | Android only. No cross-device agent, desktop linking or cloud sync. |

## Other surfaces found in names, descriptions or the manifest

| Family and example evidence | Implementation and gaps |
|---|---|
| Permission setup, Accessibility service, admin receiver, usage stats | Separate disclosures. Timer, plans, art and journal need none of these. A new site or creator rule needs its own acknowledgement. Android grants remain user-controlled. |
| Opening friction, once-only emergency access and reminders | Existing opening delay of 1–3,600 seconds. Home or pause protection for five minutes at intervention. Fifteen-minute global pause in Settings. No daily emergency token, per-app reminder or mandatory penalty. |
| Focus setup, timer, focus schedule, pause, sleep prompt | Countdown, Pomodoro, stopwatch, editable task or subject, one-tap presets, weekly timetable. Timetable starts manually. No alarm, snooze queue, scheduled auto-start or bedtime tracking. |
| Study tags, calendars, goals and exam selection | Local subject text, daily totals, date and work goal per exam, weekly study slots, new Plan tab. No separate tag CRUD, exam catalog, voice entry or generated syllabus. Existing safety caps are 50 exam plans and 50 weekly blocks. |
| Session end, badges, milestones, streaks, study stamp | New receipt on manual end or visible timer finish. One logged minute per day qualifies for a streak. Normally up to 365 days retained when local expiry evidence is trustworthy; older rows may be retained while device date is uncertain. Three badges recompute from weekly work and enabled rules. No artificial points or predicted time saved. |
| Usage detail, daily/weekly reports and distribution | Top app totals today, only with Usage Access. Journal and actual pause counts are separate. No historic per-app screen-time warehouse, productivity score, challenge ranking or report notifications. |
| Focus widget, tile, streak widget, floating focus bubble | Existing manual widget and tile shortcuts. No always-on bubble, live widget polling or streak widget. |
| Notification listener, call exceptions, batching, inbox, reminders | Open. No notification-listener access. The Lab app only declares optional DND policy access for the Android 15+ app-owned Quiet rule. Calls, dialer and system surfaces stay available. |
| Social study, groups, live focus, leaderboards, friends, challenges, share cards, referrals and creator rewards | Excluded from private offline scope. Local document export stays available. |
| Login, subscription, trials, billing, desktop pairing, online integrations, campaigns and remote experiments | Excluded. Lab removes Internet permission and hides GitHub checks. The other build variants retain the repo's opt-in release check. |
| Voice, camera, setup questionnaires and account recovery | No camera, microphone or account. No inference of user identity. Rules can be disabled and local records erased independently of system grants. |

## Native design and engineering decisions

| Choice | Alternative considered | Reason |
|---|---|---|
| Paper Skies as the fresh Lab default, retain Little Orbit and stored choices | Replace prior settings | Preserve existing selections. Original cat pilot, koi, waveform, pixel cat and headphone star have Daylight and Midnight art. |
| Native Kotlin controls with one-shot motion and bounded offline WebP scenes | WebView or continuous animated wallpaper | Real app state, no script bridge, lower idle work. The scenes are static after entry. These are native adaptations of the five concepts, not frame-identical HTML animations. |
| Today, Rules, Focus, Plan, Insights with settings in the header | Planning below the timer | Keep exams and the weekly timetable directly accessible. Countdown, Pomodoro and stopwatch share one session state machine. |
| Paginated history and rule list, indexed day count, aggregate by subject | Materialize the entire journal on home | Bound list views and avoid up to 10,000 history objects on each home refresh. |
| 2,304 KiB decoded scene cache, smaller thumbnails and light mode | Decode each card at viewport resolution | Cache limits its own retained objects. Attached views and other app memory are additional. Battery Saver or a low-RAM classification is sampled when UI is constructed. |
| Retain the same signed Lab RC package established in 0.4.1 | Issue another side-by-side package | Eligible upgrades retain Lab RC data. Other existing install tracks, including original whose signer is unavailable, remain separate; no cross-package data migration. |
| User-entered ASCII names, 20 entries per list, 512 characters total | Background browsing history or remote classification | Local deterministic matching with explicit consent. Overlapping study lists combine. An explicit denial wins. Unrecognized pages, Unicode names and ambiguous controls can pass. |
| Event-driven intervention and local timer reconciliation | Permanent foreground worker or exact alarms | Preserve battery and normal Android system UI. No promise of notification or enforcement while force-stopped. |

## Engineering handoff

* **Rules** live in Core.kt and FocusStore.kt. GuardService.kt restricts drawing to an eligible, proven app window. GranularClassifier.kt performs one bounded walk, at most 96 nodes and 12 levels. Only active site/creator rules inspect a specifically identified label. No event text, user typing, screenshots or observed URLs are recorded. The configured target list is stored locally. An app update may make these rules ineffective. Treat all granular modes as prototypes until a compatibility matrix exists.
* **Study** uses SessionStore.kt for SQLite, FocusPages.kt for timers, planning, history and summaries. The journal uses the local finish date. Sessions crossing midnight are counted on the end date. Background completion is reconciled on the next read. No learning or attention metric is inferred.
* **Permissions** are declared in AndroidManifest.xml and res/xml. Platform.kt requests the Android confirmation flow. Deactivate admin via Settings → Device Admin or Android's Device admin apps page, then uninstall normally. Revoke Accessibility and Usage Access separately whenever desired. See [Android administration](https://developer.android.com/work/device-admin) and [Accessibility services](https://developer.android.com/guide/topics/ui/accessibility/service).
* **Before wider distribution** verify on physical devices with consent. Test allow/deny in supported browser and video versions, keyboard, phone call, notifications, split screen, rotation, admin removal, launcher, permission revocation, reboot and a long idle period. Measure actual battery cost with the guard off, ordinary rules, content rules, and foreground rain separately. Use the same device, screen brightness and workload for each comparison. Keep the thermal and OS power mode consistent.
