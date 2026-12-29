# Student Focus — Round 07 FINAL merged tab-accessibility replay

This replay covers the final combined candidate including the additional parent-modal cancel cleanup. It supersedes the prior integrated-only nav QA evidence for the final compiled snapshot. No source files were edited by this QA workstream.

## Exact tested build

Final MainActivity SHA-256: `76a0ce71c6ec50d64964ffd6bac7243d9bf608199bce0d6b0db746e5761a0af7`. Exact compiler hashes and the internally unsigned build verification are recorded in this replay package. App JAR and linked resources were hashed before and after all four runs. Tests start only after the unsigned compiler verification completes.

## Evidence

**PASS: all four actual JUnit methods, repeated against the exact final integrated source.**

- Final compiled QA app JAR SHA-256: `dc43404a962f16e5c69cadb77fc5d22b1e723bc7af7db8f28921dece6f4dab48`.
- Linked resources SHA-256: `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`.
- Each API corrected 226/470 baseline matching native accessibility names to **470/470** matching names. 244 per API fixed (80 Now, 80 Time, 80 Stats, four Apps). 72 selected shortened-label states per API. All 470 paired visual words, dimensions, selection flags and order unchanged per API.
- **24/24 native navigation bar nonblank ARGB crop hashes** match the untouched Round06 baseline: 12 theme/appearance combinations per API, 320×57 pixels at the compact 200% font viewport with Insights selected. No difference from isolated or intermediate candidate. This is a nav crop, not whole-page pixel equivalence.
- Both 91-width sweeps (260–440dp) passed and exercised the actual visible Focus, Timer and Time variants. **940 tab-state observations and 182 width observations** checked; these are repeated simulated observations, not independent device trials.
- All 471 semantic rows (including summary) and 13 visual rows (including sweep summary) per API are identical to both isolated and prior merged candidate records.
- Final compiler gate and frozen input checks passed. All comparison scripts completed successfully.

All observations use the actual MainActivity and actual native Views/nodes under Robolectric 4.15.1 native graphics/simulated Android APIs 30 and 35. This is not physical handset, speech engine, system TalkBack or signed installation testing. At 320dp compact settled states the native tap targets are fully visible, single line, and at least 48dp. A manual wider layout exercises local geometry/name semantics; the 260dp label-only stress case does not assert that width is supported. No claim that the whole application's appearance or experimental blockers were physically verified.

## Reproduce

Use the included `run.sh` and `run-visual.sh` on any fresh compile output from the correct candidate, with the project's pinned SDK/Kotlin toolchain (`FOCUS_TOOLCHAIN`), the pinned QA dependencies and API30/35 instrumented jars (`FOCUS_ROBO_QA_HOME`), the compile output (`FOCUS_QA_COMPILE_DIR`), and a new absolute `FOCUS_QA_OUTPUT_DIR` for each individual run. Set `FOCUS_QA_FIXED=true`. From `evidence` within this package, the verification commands compare bundled actual records:
- `python3 ../compare.py confirmed-base final-semantic`
- `python3 ../compare-visual.py visual-base final-visual`
- `python3 ../compare-exact-final.py`

The last script compares explicit semantic and visual records against both the isolated patch build and intermediate integrated build, checks completion and exact counts, and fails on drift. Frame-time and physical device energy, actual spoken activation, platform assistive announcements, permissions/OEM/retail blocker compatibility and signed upgrade remain outside this gate. No APK is distributed.
