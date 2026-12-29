# Independent guard QA

These non-production tests exercise the project's own code using locally authored package/window/URL examples. They do not contact, install, modify or collect data from retail apps, and do not require Android Accessibility permission on a phone.

- [Field test map](TEST-MAP.md): 26 failure families, negative controls and corrective action. Start with a simple whole-app rule; selective decisions cannot diagnose a missing full-app interception.
- `harness/run.sh`: geometry, traversal budget, competing IDs, target lists, trust/read minimization, schedule clocks, locale and stable ordering. All assertions call actual Kotlin source; Android Rect and nodes are the existing fixture shims.
- `harness/run-integrations.sh`: conditional landscape detection, conflicts between Home/Shorts/creators, unsupported configurations and interactions across independently implemented features.
- `harness/run-platform.sh`: builds JUnit4 test class and invokes the compiled Android GuardService foreground proof and its production content classifier together. Robolectric supplies mock Android window/node data. Three additional candidate-only assertions exercise the production classifier with Android Node/Rect objects. This is **not** an installed retail app, actual OS service binding, overlay attachment, or phone test.
- `harness/rerun-dependencies.sh`: upstream tests for the inherited granular oracle, event router, foreground window proof, day usage and schedule/DST checks.

## Reproduce

From a local project root after installing the project's Kotlin 2.1.20 compiler jar set and Android SDK 35:

```sh
export KOTLIN_CLI_JARS=/path/to/local/kotlin-jars
export ANDROID_JAR="$ANDROID_HOME/platforms/android-35/android.jar"
QA=/path/to/independent-guard-qa
"$QA/harness/run.sh" . 415029
"$QA/harness/run-integrations.sh" .
"$QA/harness/rerun-dependencies.sh" . /tmp/student-focus-dependency-results
```

For the previous version's ASCII-only creator grammar and previous plain-Firefox-label policy use `run.sh . 415029 --baseline-contract`. The expected failures on the old version are documented. Do not flip this flag to improve a candidate score. Seed varies deterministic permutations; a repeat with a second seed tests different ordering but is not independent handset coverage.

Optional shadow-platform integration needs `QA_DEPS` (directory containing Robolectric 4.15.1 + transitive dependencies, JUnit 4.13.2), `ROBOSDK` (its matching instrumented platform jars for APIs 30 and 35), `PLATFORM_JAR` (exact candidate's compiled classes), `KLIB` (Kotlin stdlib), `ANDROID_JAR` and `PROPS`. The last variable points to Android build's merged `com/android/tools/test_config.properties` with the actual candidate resources, assets, manifest and package. Keep these local paths/dependencies outside a public release. Run `"$QA/harness/run-platform.sh"`. For the earlier class file only, set `QA_CONTRACT=previous` for the historical Firefox behavior. APK packaging/signature and real-device verification are separate gates.

All fixture labels/domains are invented (.test / .example). Use public empty fixtures and stock Settings for device UAT. No raw accessibility tree, credentials, private content, URLs or identity are required for the field report.
