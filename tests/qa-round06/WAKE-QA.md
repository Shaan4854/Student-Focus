# Round 06 | Ordinary guard wake, deadlines and teardown

Base source: `feature/reliability-round05-candidate`, a2c8f110715eb311fa30eb0d12ec0626880f71a6. Scope is the existing event-driven guard only. No APK signing, runtime installation, user settings modification, new permission, alarm, polling, force persistence or lock-screen bypass.

## Reproduced defects and minimal changes

- SCREEN_OFF already discarded foreground observation and queued deadlines. The dynamic filter omitted Android's SCREEN_ON interactive-state cue. In a fixture where the same ordinary target is resumed unlocked and the only incoming cue is SCREEN_ON, no re-evaluation occurred. The candidate registers that one system cue. It still requires current ownership, local consent/enabled state, interactive/unlocked condition, a configured target and fresh positive window proof. Lock screen, stock Settings, wrong/unknown root and disabled/revoked protection remain open. USER_PRESENT remains unchanged. No claim that any particular Vivo build emits only SCREEN_ON.
- Optional power/keyguard/preferences reads occurred outside evaluation's catch. A throwing lookup or read could escape before old overlay cleanup. These small state gates now return false on missing/unverified evidence. Target-only inspector power-mode failure or rejected Handler enqueue releases old evidence/touch rather than retaining an orphan pending flag. Unrelated content events still do not read the power service.
- If the required end/phase/schedule/delay callback was rejected by Handler, the old code could leave a timed overlay displayed without its end-condition check. Failed immediate policy-boundary rechecks and rejected pause deadlines also now forget the observation. Normal accepted one-shot deadlines and all-day proven blocks with no required deadline are unchanged. No periodic retries added.
- stopInternal previously wrote optional health information and unregistered preferences before clearing the current intervention. Simulated runtime failures blocked teardown. It now releases old evidence and queued callbacks first, marks its own runtime generation disconnected, then performs best-effort ancillary reporting/unregistration. A queued retired receiver cannot act for a newer service owner.
- The existing clock/date/zone receivers, current schedule predicates, user recovery actions, bounded transient proof retry and actual rule logic are unchanged. Tests explicitly check re-armed end/start boundaries after local clock changes.

## Verification

| Host scope | Before | After |
|---|---:|---:|
| Exact extracted production receiver registration/receiver, event route, gates, stopInternal and full evaluate decision/deadline body | 21/34 | 34/34 |
| API35-stub compile and guard decision contracts | Existing | 92 passed |
| Existing event routing | Existing | 40 passed |
| Existing quota lifecycle | Existing | 17 passed |
| Existing selective recovery | Existing | 28 passed |
| Existing bounded lease | Existing | 21 passed |
| Python source/invariant suite | Existing | 95 passed; 1 optional skip |

The new fixture executes the complete evaluator, replacing only its wall-clock read with a deterministic clock and supplying a synthetic proof outcome, usage sample, focus state and mocked Android system/Handler services. It executes actual registered-action filter, receiver, service guards, event routing and teardown bodies. It does **not** exercise actual compositor windows, Android event delivery, real permission revocation, the physical view or device battery. Twelve original failure cases plus one stale-owner variation reproduced; additional controls cover wake after end boundary, genuine active/inactive schedule, date/time/zone changes, immediate release on local opt-out plus Settings, keyguard, uncertainty, delay expiry and successful accepted deadlines.

Reproduce:
```sh
python3 tests/guard-wake/repro.py . --kotlin "$KOTLIN_CLI_JARS"
python3 tests/guard-wake/repro.py /path/to/prior/source --kotlin "$KOTLIN_CLI_JARS"
ANDROID_JAR=/path/to/android-35/android.jar sh tests/run-guard-tests.sh
python3 tests/repro-event-routing.py app/src/main/java/com/shaanguard/studyfocus/GuardService.kt --kotlin "$KOTLIN_CLI_JARS"
python3 tests/repro-usage-lifecycle.py --kotlin "$KOTLIN_CLI_JARS"
python3 tests/repro-selective-recovery.py . --kotlin "$KOTLIN_CLI_JARS"
python3 tests/repro-bounded-lease.py . --kotlin "$KOTLIN_CLI_JARS"
python3 -m unittest discover -s tests -p 'test_*.py'
```

Only deliberately revised frozen hashes are updated. The historical method-name entry for allowed resolves to GuardEligibility.allowed, which is unchanged; an explicit separate source invariant covers GuardService's read gate.

## Physical pilot remaining

On the exact candidate, use one harmless selected app and an isolated ordinary block or time window. Check normal awake launch, screen off, return through normal lock/unlock, local opt-out, and Home/Settings recovery. If the device already uses no keyguard, test interactive wake there; do not weaken an existing device lock for testing. End/start a short controlled schedule across a screen-off interval, and confirm the subsequent live proof reflects the current time rather than restoring an old overlay. Observe whether Android permission revocation/unbind releases the intervention and leaves the user able to manage recovery in stock Settings. Use a disposable emulator/handset for manual date/zone experiments where practical. Do not run on the user's phone without authorization.

Android documents SCREEN_ON/OFF as interactive-state cues rather than proof of visible screens; USER_PRESENT concerns the device user becoming present. Handler uses uptime and can be delayed in deep sleep; even an accepted callback is not a guarantee of delivery if the Looper exits. A service that is disabled, force-stopped, missing events or unable to prove foreground cannot claim enforcement. This patch adds no wake/persistence mechanism; actual OEM behavior and battery impact remain unverified.

Official sources: [Intent](https://developer.android.com/reference/android/content/Intent), [PowerManager](https://developer.android.com/reference/android/os/PowerManager), [KeyguardManager](https://developer.android.com/reference/android/app/KeyguardManager), [Handler](https://developer.android.com/reference/android/os/Handler).
