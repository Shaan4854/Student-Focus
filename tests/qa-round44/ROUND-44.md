# R44 · Optional automatic update checks: one current, visible choice

## Why this is not R25
R25 protects delivery of a pending *release result* after consent is revoked. R44 concerns the *control granting or revoking consent* before any release check is necessary. Only the original and Themes network-enabled distributions have the control. The offline Calm lab remains a negative control with no optional update UI.

## Observable contract
The Settings switch reports the persisted decision, not the position an unconfirmed click proposed. Enabling requires a fresh, explicit confirmation in the visible Activity; Cancel makes no preference or network change. Turning the switch off is immediate. If another Settings instance changes the decision, both windows should display the saved choice; an older button callback must not override a newer decision. Device-wide settings, app blocking, manual update checks and offline behavior are unchanged.

## Design / alternatives
- Reuse the tested single-use, foreground-bound confirmation already used for local erasure, rather than making a second consent state machine or altering the downloader.
- Read persisted consent on preference notification and foreground return; do not poll. Updating the widget's checked state is not itself a user write.
- Keep native Switch and AlertDialog semantics. Exposing an optimistic “on” state before permission is recorded was rejected. A stale queued click cannot affect another settings instance.
- Use the existing once-a-day release-check policy and R25 in-memory transport in tests. No new permissions, background tasks, storage schema, remote telemetry or forced update mechanism.

## Test execution
Build the original and Themes bytecode with tests/qa-round25/build-track-inputs.sh; compile-only.sh produces the offline Calm lab input. Set FOCUS_TOOLCHAIN, FOCUS_ROBO_QA_HOME (existing Android SDK/Robolectric assets), FOCUS_QA_COMPILE_DIR (built variant), FOCUS_QA_OUTPUT_DIR (new absolute directory) and FOCUS_QA_LOCALE to en-rUS or hi-rIN. Run tests/qa-round44/run-framework.sh. It runs 10 independent real Settings/Android widget journeys at API 30 and API 35 against the supplied variant, with the same source usable against the exact R43 baseline. Run the existing R25 suite for network and offline controls and R43 for destructive and Back regressions. See matched-results.txt and the separate evidence archive for outcomes.
    
Native Activity, Switch, AlertDialog, preference writes, lifecycle callbacks and actual product Kotlin bytecode execute in Robolectric. A held/withdrawn button's performClick models an already-delivered UI callback; this is not a claim about the probability of a physical ghost tap. Two Activities represent retained or co-visible Settings windows. This is not proof of a real split-screen gesture, OS task configuration, accessibility announcement, localized translation, physical device behavior or network traffic. The synthetic transport prevents live GitHub requests. No physical Vivo, store install, production signing or battery benchmark.

## Rollback
This is a candidate, not a release. Revert the R44 change to restore the R43 source state. No schema or persisted-key migration, reinstall, uninstall, data clear or Android permission change needed.
