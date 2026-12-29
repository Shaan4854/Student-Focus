# Round 03 | Quiet notifications: recovery and owned-rule integrity

## Scope and defects

Quiet is an optional, manually requested 25-minute Android priority mode, separate from a study timer. Start/pause/resume/finish and Pomodoro work/break transitions do not request, prolong, revoke or override it. Android API 26–34 opens native Do Not Disturb controls instead; the app does not create a mode or change global DND there.

The prior behavior was reproduced through the actual production AndroidQuietPort, QuietControl and QuietExpiryReceiver, using deterministic fake Android services:

- A delayed expiry removed **all** marked quiet rules, including a distinct temporary rule; a duplicate token could be deleted ambiguously. Automatic recovery now targets at most one uniquely matching feature token and, if present, its recorded ID. Older alarm tokens cannot affect a newly recorded session. A missing/mismatched marker, unreadable map or duplicate leaves modes untouched. More than one orphan on foreground reopen requires explicit recovery, not automatic mass deletion.
- A lost local record made the actual delayed alarm inert. The existing explicit, immutable, unexported receiver can now recover only the uniquely matching known URI and owning configuration activity associated with that alarm token. It neither reschedules nor activates. No local record does not grant broader authority.
- The app could activate a created rule even if the Android-reported filter or policy changed after creation. Activation now compares the returned rule with the exact requested priority filter and ZenPolicy; changed, missing or unrecognized policy is refused. Genuine explicit start still requests one temporary rule. Native edits after activation are never overwritten by reconciliation.

The requested rule permits calls from anyone, alarms, repeat callers, starred-contact messages, important conversations, media/system sounds, priority channels, reminders and events, without hiding visual effects. Other Android modes, later user edits and OS arbitration may change actual delivery. This is not a guarantee that any real call/notification will ring.

No new manifest permission, global DND mutation, listener, wakeup alarm, worker, polling loop or background persistence. The manual Stop and Android Modes routes remain available. Android owns the settings grant, activation and final policy arbitration.

## Verified host evidence

| Exact-source check | Prior | Revised |
|---|---:|---:|
| Production AndroidQuietPort, QuietControl and QuietExpiryReceiver with mocked framework services | 47/55 | 55/55 |
| Existing production QuietControl contracts compiled against API35 android.jar | 55 passed | 55 passed |
| API26, 28, 29, 30, 31, 34 synthetic framework branches | No app-owned rule or alarm mutation | Unchanged |

The eight failing previous-case assertions covered distinct-token expiry, lost-record expiry, ambiguity with a recorded ID, changed filter, edited calls/alarms policy, multiple orphan foreground recovery (two assertions) and missing policy. Positive checks also capture the **actual scheduled immutable explicit intent**, stale callback after a newer explicit start, malformed action/authority, mismatched configuration owner, grant revoked after alarm scheduling or during expiry, unreadable rules, Android user deactivation, preserved user edits, legacy unknown activation, boot mismatch and preserved unrelated native-style rules. The synthetic manager deliberately supplies foreign rules to challenge ownership boundaries; Android's actual app-owned API scope is narrower.

These are JVM/host tests with mocked Android services, not a real framework/emulator, device or notification-delivery experiment. Actual Android policy normalization, API behavior on Vivo firmware and the device's ability to deliver the alarm are unverified. If an OEM reports a reformatted/non-equal policy, activation deliberately declines rather than force applying a policy.

Reproduction:
```sh
KOTLIN_CLI_JARS=/path/to/kotlin tests/quiet-port/run.sh
ANDROID_SDK_ROOT=/path/to/sdk KOTLIN_LIB_DIR=/path/to/kotlin tests/run-quiet-tests.sh
```
The first runner optionally takes a prior source root as its argument for direct baseline comparison. Keep actual SDK and mock outcomes separate.

## Minimal real-device pilot (pending)

1. On the exact candidate package, with Android's existing DND and accessibility unchanged, open Quiet notifications. Below Android 15, verify the stock settings shortcut launches without altering any modes. On Android 15, verify no rule is created merely by requesting/declining access.
2. With voluntary Android grant, explicitly request Quiet time. Check Android Modes for this app's temporary priority rule; check category permissions visually, no private contact/message logs. If policy or mode cannot be confirmed, stop through native Modes. Do not use real emergency calls or disturb others for testing.
3. Start, pause, resume and end a separate study timer; test a work-to-break transition if already using Pomodoro. Quiet's own target should not change due to these actions.
4. Deactivate the temporary rule in Android Modes and return to the app. Verify no reactivation. Separately test normal manual Stop and expiry while another normal Android mode exists: only the Student Focus temporary rule should be removed. Test native fallback and access revocation; if access is removed, the app must not falsely confirm the rule stopped.
5. Verify the normal 25-minute target while the phone is awake, then separately while screen-off/battery saver if convenient. Android's inexact non-wakeup alarm can be postponed (and force-stop/reboot can cancel it). Never claim exact physical expiry from these tests. Reopen the app for recovery or remove Student Focus quiet time in native Modes. Don't alter the user's unrelated rules.
6. Report only app/OS version, grant state, app-owned rule state and observed recovery/expiry result. No notification contents or personal details.

Useful official references: [NotificationManager](https://developer.android.com/reference/android/app/NotificationManager), [AutomaticZenRule.Builder](https://developer.android.com/reference/android/app/AutomaticZenRule.Builder), [Alarm scheduling](https://developer.android.com/develop/background-work/services/alarms). Actual notification suppression, emergency handling under unrelated modes, and battery use remain unverified.
