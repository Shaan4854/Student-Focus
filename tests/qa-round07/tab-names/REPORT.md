# Student Focus — visible and accessible tab names

**Issue confirmed, source-only correction.** Round 06 Android navigation shortened its caption at large font sizes but named the clickable accessibility node after the full destination only. A person seeing “Stats” could encounter a node named “Insights”. That mismatch is reproduced in the real Activity’s simulated native Views. It is not evidence of a particular Vivo failure or proof that a voice command failed.

## Scoped change

One production file: `app/src/main/java/com/shaanguard/studyfocus/MainActivity.kt`. Construction, measured re-layout and selection now derive the clickable node’s accessible description from its actual visible caption, with the destination added only when different. For example, an unselected “Stats” has “Stats, Insights”; when selected, “Stats, Insights, current tab” and the existing selected flag. The normal-width “Insights” and “Insights, current tab” remain unchanged. Child labels remain decorative for accessibility, preventing duplicate focus targets. Existing routes, drawables, fonts, caption fit logic, tap targets, permissions, storage and timers are unchanged.

Historical Round 5 layout tests specifically required *only* the full accessible destination even when the visual caption was shorter; those tests and records remain frozen for that branch. The new acceptance test retains the destination and measured-size protections but requires the visible word first. [Label in Name guidance](https://www.w3.org/WAI/WCAG22/Understanding/label-in-name.html) motivates this change; this test does not assert whole-app WCAG conformance.

## Paired results (Robolectric 4.15.1, native graphics)

Real MainActivity launches and normal click handlers. Same test input for untouched and patched sources; synthetic local settings only. The fixture finds the clickable tab through its visible child instead of the name being tested. It checks actual `AccessibilityNodeInfo` content description, selected state, focusability and clickability. Tests cover all six themes × Daylight/Midnight on each of simulated API 30 and 35.

| Per simulated API | Round 06 baseline | Tab-only candidate |
|---|---:|---:|
| SDK 30 exact expected accessible names | 226/470 | 470/470 |
| SDK 35 exact expected accessible names | 226/470 | 470/470 |
| Visible-caption/selected-flag/width/height differences between builds | — | 0/470, on each API |

Each API’s 244 mismatches were 80 “Now”/Today, 80 “Time”/Focus, 80 “Stats”/Insights, four “Apps”/Rules. The *same* states were compared. 72 shortened targets were selected. 16 shortened-label observations came from a below-supported 260dp label-only stress case; the remaining 228 were seen at ordinary 320dp width with 200% font. The 470 are repeated tab-state observations, not 470 distinct devices.

The 320dp settled views (230 tab observations per API/build) were fully visible, clickable and focusable, with one-line captions and 62–63 × 53dp targets. Checked initial construction, immediate click, settled click, wide 700dp measured re-layout, narrow again on the same native target and fresh Activity after resetting 200% font to 100%. The shadow display was set to 320×533dp: 700dp re-layout proves local name/geometry, not actual tablet bounds or device resizing. A prototype test initially asserted global visibility outside the fixed simulated display on both builds; that invalid assertion was scoped to the actual 320dp display and both test variants rerun.

## Visual and structural regression check

The actual native navigation bar (320×57 pixels, 200% type, Insights selected) was drawn into a bitmap for each theme and day/night choice under each SDK. All **24/24 before/after** ARGB pixel digests were identical; crops were nonblank. A separate 91-width sweep from 260 to 440dp on each SDK observed “Focus”, “Timer” and “Time” in the actual View and explicitly checked the matching programmatic name for each measured width. This is simulated rendering, not handset screenshots or a frame-time measurement.

The historical shell source guard passed 5/5 on Round 06. Two exact-string assertions caught the changed map assignment and the former fixed name. The separate `motion-shell-contract.patch.txt` asserts a single stored native nav object, stable shell, real caption-derived selected name and measured-layout refresh; all five then pass. Apply this test-only patch on the candidate if replaying the complete host suite. The prior Round 5 matched layout data is unchanged.

## Build and reproducibility

- Exact source parent: [Round 06 commit](https://github.com/Shaan4854/Student-Focus/commit/510a4c566cafbd9e2d3962212702501c818738a6), recovered from source ZIP SHA-256 `ea646aba70b9261f87e43be1a071de6f4a79aece187f3ee0514881c36d9563e0`.
- Production file SHA-256 `c919d6c69f3723981431db6e05e2338cef4403daf72c54c71fad7cb13133df76` → `0da918a2f3028430787356ec74cd6d8fae53abd22f1807c8be73591b127e4e97`. Scope patch SHA-256 `55bc347c2ab753872a540b8539e469d4ea937ff95006ffc07faaa3a556db7b6d`.
- Both full internal unsigned builds completed with pinned Kotlin 2.1.20, SDK 35, AAPT2, D8 and zipalign, including CRC/manifest gates. Resources are byte-identical (`33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`). Baseline unsigned artifact reproduced Round06 bytes (`259da8254bf41edec09f7846b3b4775e612b20f351c9ac2e6e1b0bf2696d6ab5`); tab-only unsigned QA build SHA-256 `8e3adf033030f50813eab14a3a51f3f9b5b105e8d9d32e2655cdba00d774387e`. No APK is distributed with this package. The unsigned QA app JARs in this run are `911697a37651633ddb54a7fd0a1f20d361f4eb70352d7b1aa1ade645660b7caa` and `0a01c2744cc111232a03c28639538ed910cfde705d43b3e84ac9cba1e588ff8c`; ZIP timestamps can change JAR container hashes across sessions.
- Restore the pinned toolchain with the project’s `tools/bootstrap.py`. Use JVM 21, `FOCUS_TOOLCHAIN`, and `FOCUS_ROBO_QA_HOME` with the 36 SHA-256s pinned in the parent’s `tests/qa-round03/independent/DEPENDENCY-SHA256.txt` plus `android/{android-all-instrumented-11-robolectric-6757853-i7.jar,android-all-instrumented-15-robolectric-12650502-i7.jar}`.
- Check out two copies of the parent; use `git apply adaptive-label.patch.txt` only in the candidate. In each version call `bash tools/compile-only.sh <new absolute compile directory>`. For each run, set `FOCUS_QA_COMPILE_DIR` to its corresponding compile output, `FOCUS_QA_OUTPUT_DIR` to a fresh absolute output, and `FOCUS_QA_FIXED=false` (baseline) or `true` (candidate). Run `bash run.sh 30 35`, then `python3 compare.py <baseline-output> <candidate-output>`. Use a **new** output directory for `bash run-visual.sh 30 35` and compare with `python3 compare-visual.py <old-visual-output> <new-visual-output>`. No install, signing, debugger or device permissions needed.

## Unverified

No speech input, actual Voice Access matching, TalkBack wording/pronunciation, OEM firmware, physical Vivo Y28, APK install/upgrade, energy or retail blocker behavior was tested here. Do not infer this UI correction fixes the unrelated experimental blocker.
