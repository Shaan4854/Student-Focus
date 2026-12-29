# Round 11: a five-minute break must last five minutes

**Status: source candidate, not a signed update.** Parent: published Round 10 commit `a26bf72f17c3d105feddc0ebfac19b7b9a4ddf64`, tree `2e148a799287b0a467e301d71776992dbd97ad57`. Both input archive SHA-256 and all 430 tracked entries were checked. This change concerns ordinary app-block recovery, not selective-feed recognition.

## Defect and fix

**Verified in matched host code, not reported as witnessed on a handset:** select the override from an intervention (5 minutes) or Settings (15 minutes). One minute later, move the civil clock three hours forward. R10 treats the pause as over and can block immediately. Move the clock backward instead and it may keep protection paused for hours. With an expired positive deadline still saved, rolling the clock backward could even revive the old pause. In the forward case a user promised four more minutes had none.

Three clients now use the same clock: the service's decision and exact existing deadline, Settings, and the protection status adapter. Ordinary same-boot pauses use the amount of elapsed real time since the confirmed grant, not wall-clock arithmetic. The original wall key is retained for version compatibility; a companion record stores only the duration, elapsed anchor, original deadline and boot identity. No selected apps, screen content, or study data are added. The guard never needs a per-second update. Explicit Resume/disable overrides all older records immediately. A settled marker prevents an expired break from returning after an ordinary clock change. A new intentional grant replaces that marker, even if it has the same wall deadline.

**Evidence unavailable after restart:** offline software cannot prove how long the phone was powered off or whether its calendar clock was corrected. A new boot therefore counts only provable elapsed time since boot against the remaining grant. Even a large forward correction does not unexpectedly re-lock the user. On the first observed transition it carries forward the remaining bound, not a fresh five or fifteen minutes on every observed restart. If the Android boot count is unavailable, a different process identifier may mean a process restoration rather than reboot; the longer of the two plausible bounds wins. A previously expired grant whose expiry was never observed *can* briefly remain paused after boot, e.g. if the phone was powered off throughout. This is a deliberate bounded bias toward recovery; the user can resume immediately. Powered-off time and repeated unobserved reboots are not exactly measurable.

**Compatibility:** an active legacy wall-only grant is adopted on first read using its *remaining* time (not a fresh 15 minutes), capped at the maximum supported break. An expired legacy grant is not restarted. A clock correction before this first migration cannot retrospectively be reconstructed. Malformed, mismatched or out-of-range companion metadata follows the same path. A wrong-typed primary setting is repaired with one bounded, explicitly resumable break, not a crash or an indefinite lock. Ordinary disabled/expired-state reads do not continually write, add wakeups, or introduce polling. A grant, adoption, boot-transition checkpoint, or first observed expiry may write preferences. Physical battery savings have not been measured or claimed.

## Evidence

- **Matched production logic:** `PauseCases.kt` via `repro-pause.py`: exact R10 **58/127**; candidate **127/127**. These are assertions, not 127 phones or independent user journeys. Uses the actual service evaluation and emergency action bodies, the Settings mutations and status-reader expression, with deterministic window proof, preferences, boot identity and clocks. Tested normal/exact deadline, ±3-hour changes, immediate Resume, process restore, boot, consecutive observed reboots, unverified boot identity, missing/corrupt/legacy state, and 100 repeated evaluations without an additional write or outstanding job.
- **Compiled Android code in Robolectric 4.15.1**, simulated API 30 and 35: both tests pass on both APIs. One opens the real merged Settings screen, taps **Pause for 15 minutes** and **Resume now**; the other invokes the actual service emergency pause handler on a constructed service. Both use framework-backed app preferences and directly sample the shared Android adapter with controlled clock arguments. This is not a physical tap on an OS-attached accessibility overlay, real clock change, or retail device reboot.
- **Production scope:** 70 original app files byte-identical, three changed, one helper added. The only differences in `GuardService.kt` are the shared pause getter/setter. Unchanged: rule/schedule and limit algorithms, usage-event accounting, content classifier, manifests and components, permissions, Device Admin, resources, observer/event subscriptions and database schema. The prior visual regression inventory was reviewed: updated only the two intentionally changed service method hashes and added a hash of the new helper.
- **Regression gates:** 36/36 existing host groups green on the final tree; Python 113 passed, one optional historical byte-equality test skipped as documented below. Retained R09/R10 focused host results 26/26 and 20/20, and retained R10 Home framework test passed on each of API 30 and 35. See the measured summaries.
- **Toolchain:** pinned Android SDK/build-tools 35 / Kotlin 2.1.20 / D8 8.9.35: AAPT2 resources, all sources, Kotlin/JVM, D8, manifest/permission allowlist, zipalign, archive integrity and input freeze checks passed. See build and gate summaries. No signing, release or installation.
- **Unverified:** hardware/Vivo Y28 5G Android 15, OEM broadcast timing, real boot/clock correction and battery use. Nothing here proves that a previously missed YouTube/Instagram block on that handset was fixed. No change to voluntary consent, immediate recovery or stock Settings access.

## Reproduction

From the candidate source, set `FOCUS_TOOLCHAIN` to an existing pinned toolchain (`tools/bootstrap.py`, `tools/BUILD.md`); set `JSON_JAR` to verified org.json 20240303. Use a new absolute output directory per run.

```sh
python tests/qa-round11/repro-pause.py /path/to/exact-r10 --kotlin "$FOCUS_TOOLCHAIN/kotlin"    # expected failing baseline
python tests/qa-round11/repro-pause.py . --kotlin "$FOCUS_TOOLCHAIN/kotlin"
python tests/qa-round11/review-delta.py /path/to/exact-r10 .
bash tools/compile-only.sh /new/absolute/build-dir
FOCUS_QA_OUTPUT_DIR=/new/absolute/host-dir bash tests/qa-round07/run-host-reference.sh
FOCUS_QA_COMPILE_DIR=/new/absolute/build-dir FOCUS_ROBO_QA_HOME=/path/to/robo \
  FOCUS_QA_OUTPUT_DIR=/new/absolute/framework-dir bash tests/qa-round11/run-framework.sh
```

Framework layout: `deps/` contains JUnit 4.13.2, Maven dependencies of Robolectric 4.15.1 and the classes JARs from AndroidX Test Monitor 1.7.2 / Espresso idling resource 3.6.1. `android/` contains `android-all-instrumented-11-robolectric-6757853-i7.jar` and `android-all-instrumented-15-robolectric-12650502-i7.jar`. For the full historical Python self-tests set `FOCUS_QA_BASELINE_ZIP` to the original 0.4.3 Source-QA archive (SHA-256 `2d90c521b3e49c21c54f9fe493acb0fb901cb97b28dc24692a10b1355ffa0cff`). Older theme-only whole-policy byte equality is not the acceptance criterion for an intentional clock-behavior change; an exact pre/post production scope check is supplied.

**Rollback:** source only; use the R10 candidate branch. No database migration or install is needed for source reversal. If a separately signed test build is ever deployed, resume any outstanding test break first. Do not uninstall or erase a user's existing app/data.

Android timebase reference: [SystemClock.elapsedRealtime](https://developer.android.com/reference/android/os/SystemClock#elapsedRealtime()). Platform documentation states this clock includes deep sleep; that is a platform contract, not a measured phone test.
