# A focus-only app rule follows the Pomodoro, not the clock on screen

This test asks whether a student can use a chosen app outside study time, lose access only during a work interval, and regain access as soon as the break starts. Previous rounds exercised timer restoration, scheduled blocking and daily usage limits separately. Here the actual timer ledger and the actual blocking service share state in one simulated Android application process. No production change was necessary.

| Journey | Required observation |
|---|---|
| Start from Today and stay in the chosen app through two work rounds | The attached interruption is present at elapsed 59,999 ms, gone at 60,000 ms, still absent at 119,999 ms, back at 120,000 ms and gone at 180,000 ms. No second app-entry event drives these boundaries. There are two logged interventions and exactly one completed timer history row for the original session ID, with 120,000 ms of study. |
| No session, pause, resume | Before starting, the target is usable. After starting, entering it interrupts. Tap the Pause session control, then re-enter: it stays usable even after 70 seconds. Resume and return: the interruption reappears. |
| Independent all-day rule | During rest the focus-only target opens, while a separately configured ordinary target still shows its own interruption. Its Home button dismisses the panel. |
| User's five-minute protection pause | Tap Pause all protection during the first interruption. The second work interval is genuinely active but returning to the target does not attach another panel. |
| Different foreground when the break ends | Changing window proof to a different app before the second work interval prevents the service from covering it. Returning to the target produces the second acknowledged interruption. |

## Scope and evidence

The fresh compile used the exact Round 29 source (commit b1fef91ca1f4c4d0cb80691b6ae05445180e2ace, 543 files, input ZIP SHA-256 4d98432e404aa910d1b46aeee6f004c23ff0e7dbb2768e7f6b8bcecaf66f8893). Package checks, ZIP integrity and alignment passed; the internal unsigned Calm APK has SHA-256 196a6cca440eaa71da6ccf43ad72aef3be55c11c4b757f5da51b9070c0e9b7c5, identical to Round 29. There is no new APK distribution, signing, production migration or phone install.

See [the final matched results](matched-results.txt). Distinguish the five new journeys on each SDK from six retained Round 29 daily-limit regressions per SDK. These are simulated executions, not a feature-coverage percentage. The SDKs were Android 11 and 15, English resources, native SQLite, real Activity controls, service callbacks and attached Views. The two-round plan and rule configuration were seeded through app preferences and its rule-save API. Window focus metadata, app entry and elapsed time were supplied by the test; real-world deadline punctuality, settings toggles, OEM process survival, accessibility-service binding, compositor, battery and physical Vivo/retail behavior remain untested.

Fixture corrections: explicitly install the second synthetic app in the package manager so it is a valid target; clear only the disposable session ledger between methods so pre-existing test history is not mistaken for duplicates. The final assertion requires one total archive entry and the original session ID. These changes are not app fixes.

## Reproduce or remove

Compile with the pinned Android/Kotlin dependencies using tools/compile-only.sh. Set FOCUS_TOOLCHAIN, FOCUS_ROBO_QA_HOME, FOCUS_QA_COMPILE_DIR and a new absolute FOCUS_QA_OUTPUT_DIR as documented in the previous round. Run bash tests/qa-round30/run-framework.sh and then bash tests/qa-round29/run-framework.sh with a different output directory. The first script reuses R26's synthetic window fixture, not its test methods. Omit tests/qa-round30 to roll back; no personal data or permission changes are involved.
