# When website protection is switched off with a browser tab still open

The question is whether a native Accessibility inspection already queued for a newly displayed website can outlive the user's choice to turn filtering off, pause it, or disconnect the service. Checking only whether a panel vanishes would miss inspections that keep running unnecessarily. Conversely, re-enabling protection must not recycle a previously blocked URL if the tab or browser has since changed.

## Evidence

The fixture creates one Chrome deny rule for a fictitious domain using the app picker, Rules editor, local comparison consent, and Save. The compiled Settings page's real master and pause controls and the native SQLite store are used. A counted test binder reports requests for the focused windows used for proof. Controls assert correct granular content/selection event subscription, visibility and detachment of actual host Views, intervention count, preservation of the rule and absence of any mutation of Android's accessibility selection setting.

1. Queue an inspection on navigation from an ordinary page to a matching site, turn protection off before the queued check, drain beyond its interval and replay a content event. Expect no new window proofs or stops.
2. With a blocked page shown, turn protection off, change the tab to an ordinary page, then turn on again. Only a subsequent matched address may show a fresh stop.
3. Use the 15-minute pause while a tab is blocked. Disconnect and reconnect the service and deliver a content event. No stop or new window proofs until the user explicitly resumes.
4. Unbind between a navigation event and its delayed proof. Toggling the app's master switch does not stand in for a system rebind. Only after modeled rebind can the already-open blocked tab be recognized again.
5. Turn the master off while the service is disconnected. Reconnect with a blocked address and deliver more events. Local off still applies; explicit On restores protection without recreating a rule.
6. Reconnect with a different, unconfigured browser displaying the same blocked address. No inherited interruption. Returning to the configured browser still works.
7. Reconnect in the middle of editing the address. Only an unambiguous displayed blocked host interrupts; a typed URL and then an ordinary page stay usable.

## Decision and limits

No new production code, permissions, watchers, polling, settings changes or heuristics are needed where these controls pass. A stored enabled rule is not the same as active enforcement. These tests explicitly separate the app's local switch, temporary pause, and the system service lifecycle. R38 ordinary browser-rule journeys and R48 local consent controls are retained separately. Remove this test directory to roll back this QA-only round.

This is not a retail-browser test or actual Android permission dialog. Robolectric runs the native Android widgets, SQLite and production code with synthetic package records, authored view trees, a modeled foreground and controlled service lifecycle. The fixture holds the browser foreground constant while triggering the Settings action to isolate delayed work; it is not a recording of normal multi-app navigation. The counter measures calls to enumerate windows in this path, not every Android IPC, every field getter or physical energy. No actual URL traffic, personal browsing history, handset, Vivo-specific behavior, signing, release update, timing guarantee or battery measurement.

To reproduce, run tools/compile-only.sh with the pinned SDK/Kotlin tools and a new absolute output directory. Set FOCUS_QA_COMPILE_DIR to that directory, FOCUS_TOOLCHAIN and FOCUS_ROBO_QA_HOME to the existing tools, then run tests/qa-round60/run-framework.sh for en-rUS and hi-rIN with fresh FOCUS_QA_OUTPUT_DIR values. See matched-results.txt for measured results.
