# Round 26 | Does protection let go of split screen, then come back?

**Result:** With one harmless whole-app target and one selective browser rule, the existing Round 25 implementation passed nine new journeys on both simulated Android 11 (API 30) and Android 15 (API 35). **No production fix was justified.** This branch adds a replayable fixture and evidence, not a new release or a claim about the owner's handset.

## What a user could observe

| Change tested | Result |
| --- | --- |
| A whole-app interruption is on screen; split opens, closes, and the user presses Home | The old View detached in split. A single window-removal event restored the interruption only after fullscreen proof. The actual Home button detached it and emitted an ordinary Android MAIN/HOME intent. No launcher was opened. |
| Android lists only one application window, but flags it as picture-in-picture | The old View detached even with deliberately *large* bounds, isolating the PiP flag from the minimum-size check. PiP exit alone recovered the validated fullscreen app. The real five-minute Pause button also left the browser open. |
| A blocked website enters split; unrelated content events arrive | After the bounded recovery opportunity, eight unrelated signals and four more simulated seconds caused no new active-root/window-list lookups by this service. A subsequent bounds-change cue recovered the same blocked site. This is **not** a battery benchmark or a claim that all Android background activity stopped. |
| Split exits to the other configured app, on an allowed site | No whole-app panel leaked across. The allowed browser remained open; a subsequent navigation to the configured denied host showed the browser-specific interruption. |
| Old browser root and focused window disagree about window ID | No interruption while IDs disagreed, including after the short retry. A fresh focus cue with matching IDs restored it. |
| PiP exits to an unrelated app while the event still names the browser | Both a stale package-tagged removal and a subsequent stale state event failed open. No extra interruption count. |
| Split exits into address editing, keyboard, missing address, then an allowed site | No remembered blocked URL was reused. Only fresh evidence for the denied host produced another interruption. |
| Split exits but Android reports only a title change | No active-root/window-list read or interruption on that cue. A later active-window cue restored the interruption. This directly illustrates one limit: absent a trustworthy cue, the app does **not** poll for a return or promise immediate enforcement. |
| A browser content check is queued just before split, or before a user's pause | Neither old check resurrected an interruption. A later verified fullscreen return attached once; the user's Pause also applied to the other configured app. |

Interruption counts were read back from disposable native SQLite, not inferred from calling a classifier. The test checks whether the previous View was actually shown/attached and then detached. Synthetic address controls never contain a real user URL. Comparison used fresh rule/session state for each case.

## Evidence and limits

* Exact input: public R25 commit `deac4747d234828ec29d4370678a6e4722720063`; 526 tracked paths; tree `e4e093bc5b03133374bf1df05f017ba0ca29fa7a`; source ZIP SHA-256 `c7a304f2fe9e5ef8428b0a86aa36a834cb64f4814b2b58c98fa437d7f62b14f7`.
* Recompiled the unchanged app and confirmed the internal unsigned Calm assembly **matches** the R25 SHA-256: `196a6cca440eaa71da6ccf43ad72aef3be55c11c4b757f5da51b9070c0e9b7c5`. Package-component, permission, alignment and archive-integrity gates passed. No APK is supplied.
* Production service, classifier, asynchronous work, rule persistence, framework-managed overlay attachment, and real button callbacks were exercised under Robolectric 4.15.1 with native SQLite. The two runs assert the actual SDK at runtime. The accessibility system's window metadata, node trees, installed identities, and event timing are simulated. Home is an observed intent, not a physical launcher test.
* Independent regression: R24's 13 YouTube whole-app/Home/Shorts/creator/grace journeys passed on API 30 and 35 against the same build. These are 13 repeatable cases, not 26 different features. Not all historic tests were rerun. See [raw pass summaries](matched-results.txt).
* During fixture development, a prior scenario's deliberate five-minute pause survived into following cases. This was a test-state isolation problem, **not** an app failure. Every final case resets its own disposable pause state. The final runner additionally asserts its API label inside each test; preliminary runs without that assertion were excluded.
* No retail browser, physical Vivo Y28 5G, OEM task-management policy, accessibility grant, compositor/input dispatch, device battery, or Android split-screen gesture was tested. A stable simulator result cannot explain Shaan's reported device failure. No permissions, rules, polling, content reads, or application behavior were changed. No account, user browsing, signing, installation, or publication was needed to test these paths.

## Next device check (voluntary)

On a known *signed* build, separately try one harmless whole-app rule and one test domain. For each, record only the build and Android/browser versions, whether it interrupts in fullscreen, releases in split/PiP, and returns after expansion. Try the interruption's Home and Pause buttons. If fullscreen fails, the app's local diagnostics reason is more useful than repeating this simulation. Do not send browsing histories, private URLs, or account data. Do not uninstall, clear data, or weaken Android settings for this test.

## Reproduce / roll back

Point `FOCUS_QA_COMPILE_DIR` at the unsigned Calm compile output, `FOCUS_TOOLCHAIN` at the pinned Android 35/Kotlin toolchain and `FOCUS_ROBO_QA_HOME` at the offline Robolectric dependency folder with the API 30/35 jars. With a new absolute `FOCUS_QA_OUTPUT_DIR`, run `bash tests/qa-round26/run-framework.sh`. Use another output directory for `tests/qa-round24/run-framework.sh`. No signing key is used. Rollback means removing the new `tests/qa-round26/` folder; there is no data or runtime migration.
