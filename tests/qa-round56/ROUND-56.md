# R56 · A new app rule belongs to the app the user actually chose

Open Rules, choose an installed app, then uninstall it in Android before pressing Save. The R55 editor still saved an enabled rule for the now-missing package. A replacement using the same package name but a different Android UID could inherit that pending choice. Neither an installed-app row nor the text in a still-open editor proves that the selected app is still available.

A second issue concerned the choice itself. Replaying a previously delivered native ListView choice after canceling the picker opened another editor. If a search update put a different package at the same index, a retained row callback could open the other package. These delayed-callback checks deliberately dispatch through native widgets; they are not a measured frequency of real touchscreen failures.

## Change

- Bind each launcher row to the package, display label and Android UID it represents. Ignore result callbacks from a withdrawn picker, inactive Activity or a row no longer matching the active search result at that index.
- At Save for a newly picked rule only, check Android's current information for that package, its UID and enabled state. If the package disappeared, the lookup is indeterminate, its UID changed or Android disabled it, keep the draft open, give an actionable message and write nothing. Cancel and explicitly select an available app to start again.
- Keep previously saved rows editable and removable. Turning off and deleting the original row must work even when the app is absent. No new installed-app inventory, polling loop, receiver, permission, data migration, account, background job or enforcement mechanism. No new lookup during idle rendering or timer updates.
- Trade-off: these one-shot PackageManager reads happen on an explicit Save; they are not atomic with Android's package lifecycle or SQLite and no UI-latency measurements were made. Blocking after a previously **saved** rule's package disappears/returns is a separate policy question. This is not a certificate identity check, an unconditional detector of reinstall with the same UID, or a promise to notice every launcher component or role change. The guard still performs its own eligibility checks.

## Evidence

The seven new journeys use the built MainActivity, native search widget, list rows, dialog buttons and the production SQLite rule store under Robolectric. The controlled PackageManager supplies fictional launcher identities, uninstall/reinstall and disabled state. Checks cover (1) removal before Save and empty search after reopening, (2) changed-UID replacement followed by explicit fresh selection, (3) disabled target, (4) stale row activation after Cancel, (5) index reused by another package after searching, (6) normal Save and duplicate tap, (7) turning off then deleting an absent app's previously saved rule. Assert target identity, row existence, enabled state, draft feedback or recovery where applicable.

See matched-results.txt and the separate raw logs for the exact result on R55 and R56, simulated API 30/35 × en-US/hi-IN. Language configuration is asserted; it does not prove all app copy is translated. R31 retains valid opening-delay selection and guard release, and R34 retains viewport/touch behavior. No production resource, permission declaration, schema, service, rule engine or release branch changed. No handset, retail app, Android installation, physical battery measurement or signing test.

## Reproduce and roll back

Use the pinned SDK/Kotlin and Robolectric artifacts from earlier rounds. Run tools/compile-only.sh with a new absolute output directory for each source revision. Point FOCUS_QA_COMPILE_DIR at the built directory, FOCUS_TOOLCHAIN at the pinned SDK, FOCUS_ROBO_QA_HOME at the tests' deps/android directory parent, and FOCUS_QA_OUTPUT_DIR at a new absolute directory. Run this folder's run-framework.sh once per FOCUS_QA_LOCALE (en-rUS, hi-rIN). Run the R31 and R34 runners against the candidate with separate outputs. No signing key is required.

To roll back, restore MainActivity.kt from R55 on your candidate branch and remove tests/qa-round56. No uninstall, clearing application data, permission changes or schema rollback is necessary.
