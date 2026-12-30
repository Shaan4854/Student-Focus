# Opening delay: from choosing an app to getting it back

**Question.** When a student chooses a two-second pause, does the selected app actually reopen at the boundary? Does an ordinary window notification restart the wait? Can an old button affect a new visit?

## Four journeys and their acceptance checks

| Journey | Observation required |
| --- | --- |
| Create the rule on the empty Rules screen | Tap **Pause before opening**, search for a synthetic launcher package, select its row, try saving zero seconds. The dialog stays open with an error and no rule exists. Save two seconds instead: exactly one DELAY rule persists for that package. On target entry, the attached panel identifies the saved app and duration, remains at 1,999 ms and detaches at 2,000 ms without another event. The journal records one intervention. |
| Repeat a window signal while waiting | A second same-target event during a three-second wait preserves the same view and original deadline. Another event after expiry does not rearm it. A genuine departure followed by a new target entry creates a fresh panel and the second journal entry. |
| Leave early and return before the first deadline | Keep a reference to the old panel's Pause button. Leave and return; invoking that detached listener cannot pause protection on the new panel. The first visit's deadline cannot release the second panel. It detaches at its own three-second deadline, with two interventions total. |
| Leave without waiting for a long delay | A 3,600-second delay offers the standard Home and voluntary five-minute protection pause. Home emits an Android HOME intent and removes the old view. On a later entry, tapping Pause removes the new panel and it stays absent on immediate re-entry and after another ten seconds. No system navigation is intercepted. |

## Evidence and boundaries

See [matched JUnit results](matched-results.txt). Fresh build from Round 30 commit a9a8b5c121ec8e215843ffcd09abc6558e0031e2 (547 source files; input ZIP SHA-256 57327f35ce01db357dc177a466b6ef19b6a5e15e7d7b6083fa31358672193cfe). Internal unsigned Calm APK SHA-256 196a6cca440eaa71da6ccf43ad72aef3be55c11c4b757f5da51b9070c0e9b7c5, byte-identical by digest to R30; package checks, zip integrity and alignment passed. No app code, permissions, signer or user data changed.

The new suite uses Robolectric Android 11 (API 30) and 15 (API 35), English, a synthetic selectable launcher app, real Activity dialogs and input validation, GuardService, native SQLite and actual attached interruption views. Only the first scenario creates a rule through the picker; the other three use the app's rule-save API for setup. Multi-app foreground metadata, entry events, service connection and the monotonic clock are fixture inputs. Clicking a detached saved button deliberately exercises a stale-delivery negative control; a person cannot tap an invisible view. The retained regression is Round 30's five focus-linked journeys per SDK, not the entire historical suite.

Early harness runs counted the delay from the end of the rendered frame rather than the original app-entry event. That incorrectly treated attachment time as extra wait budget. Final tests sample the monotonic clock before delivering the entry signal and assert just before and at the resulting deadline. This is a test correction, not a production fix. No phone or retail app was used. This does not establish precise real-device latency, OEM background survival, device-specific app visibility, battery consumption or compositor behavior.

## Reproduce

Build an unsigned local Calm candidate using tools/compile-only.sh and the pinned SDK/Kotlin tools. Export absolute FOCUS_TOOLCHAIN, FOCUS_ROBO_QA_HOME, FOCUS_QA_COMPILE_DIR and an unused absolute FOCUS_QA_OUTPUT_DIR. Run `bash tests/qa-round31/run-framework.sh`. Repeat with a different empty output path and `bash tests/qa-round30/run-framework.sh` for the regressions. No network or device credentials required with the dependencies cached. Rollback: omit the new tests/qa-round31 directory.
