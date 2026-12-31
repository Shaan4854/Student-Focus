# R53 · Scheduled short-video protection on a screen already open

**Question.** Does a chosen social short-video rule interrupt at the start of its configured window and release at expiry, without reopening the feed or mistaking chat or an unknown view for a full-screen short?

**Setup.** Reuses the round 37 authored, system-flagged app picker and social-player fixtures; no installed retail application is used. Each case creates the app-specific Reels or Spotlight rule through the compiled Rules UI, reopens that same rule, enables its daily time window, uses Android time pickers and saves. Assertions on the production native SQLite store require an unchanged row ID, correct package, CLIPS mode, enabled bit, all-day-of-week mask and both minute values. A fixture drives the civil clock and paused Android event looper. Pure schedule changes do not emit another accessibility event. The interruption must be an attached, visible host View with the correct reason, not merely an active scheduled rule in settings.

| Case | Observable behavior under test |
|---|---|
| Instagram Reels, Facebook Reels, Snapchat Spotlight (one case per package) | Enter a known player before the start. No interruption before the minute. Exactly one interruption, with a real voluntary Pause button, at the start. Same panel immediately before expiry. It detaches at expiry, drops selective content subscriptions, and does not create a second receipt. |
| Ordinary feed then chat/conflicting and unrecognized evidence | The ordinary screen stays open as the schedule starts. Chat-over-player and unknown shapes stay open. Only a subsequently recognizable player triggers an interruption. |
| Foreground Snapchat with a foreign resource marker | A recognizable ID belonging to a different app is not enough. Only the Snapchat fixture's own known marker may trigger a panel, and returning to feed releases it. |
| Pause spans two schedules | The normal five-minute Pause control removes the first panel; no interruption on a different foreground app whose rule becomes active during the pause or on its subsequent expired rule. |
| Overlapping windows for two apps | An earlier foreground app must not win at the start. Expiry of its rule does not release the other app's valid interruption, but switching back to the now-unrestricted first app does. A newly attached panel on return to the still-active app is counted separately. |

**Scope.** Android APIs 30 and 35, en-US and hi-IN resource qualifiers, native SQLite, compiled Student Focus Kotlin, authored accessibility package/node/window records and Robolectric WindowManager/clock. The three app-specific positive cases use the same timed interaction pattern. Interface text is not a translation audit. No added polling, permission, wakeup, retention or restriction. YouTube Shorts, real social app layouts, vendor service lifetime, real event timings, battery and Vivo Y28 behavior are not measured by this suite. No signed APK or deployment.

**Replay.** Build a fresh unsigned host input with tools/compile-only.sh; provide FOCUS_QA_COMPILE_DIR, FOCUS_TOOLCHAIN, FOCUS_ROBO_QA_HOME and a new absolute FOCUS_QA_OUTPUT_DIR. Run bash tests/qa-round53/run-framework.sh per FOCUS_QA_LOCALE=en-rUS or hi-rIN. See matched-results.txt for observed counts. Undo by removing tests/qa-round53 only; no app data or migration changes.
