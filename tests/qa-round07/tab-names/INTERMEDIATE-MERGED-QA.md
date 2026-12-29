# Student Focus — Round 07 exact merged tab-accessibility gate

**All four matched native-view methods passed on the merged candidate.** The actual compiled application combines the narrow caption/accessibility name correction, planner recovery and nested rule modal corrections. This report confirms the tab-name correction still works in the integrated binary and preserves the native navigation appearance; it does not claim physical-device compatibility.

## Exact frozen tested inputs

- App source file: `app/src/main/java/com/shaanguard/studyfocus/MainActivity.kt`, SHA-256 `95830633a8291f4ea3357b710af68b4af78bddb9fc28e4bd7717277a6fdb31db`.
- Fully compiled JVM QA app JAR SHA-256 `78033649b023ec66f69b0ee36420c25b1259a9515f4ba898456bcc04564b5054`.
- Linked resources SHA-256 `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`.
- Full internal unsigned compiler verification finished before the replay; app JAR and resources were hash-checked again after the runs with no changes.
- Robolectric 4.15.1 native graphics with the instrumented Android API 30 and API 35 frameworks, actual MainActivity, actual native views/nodes and local synthetic preferences. No handset, installation, signing, real user data, elevated permissions or speech service.

## Verification

| Exact checkpoint | API 30 | API 35 |
|---|---:|---:|
| Round06 incorrect/pre-fix matching names | 226/470 | 226/470 |
| Round07 isolated corrected names | 470/470 | 470/470 |
| Round07 exact merged corrected names | **470/470** | **470/470** |
| Visible label/selection/target dimensions/order identical to baseline | 470/470 | 470/470 |
| Selected shortened targets covered | 72 | 72 |
| Before/after native 320×57px nav bar ARGB crop SHA-256 pairs identical | 12/12 | 12/12 |
| Actual View width/name sweep | 91/91 | 91/91 |

Each API had 244 corrected names: 80 Now, 80 Time, 80 Stats and four Apps observations. The names start with the actual displayed caption, append the original destination only when different and preserve the current-tab state. Selection, native clickability/focusability, relayout and reset to 100% font were tested. At 320dp supported compact settled states the five accessible tab targets remained completely visible, single-line and at least 48dp. At each SDK all six existing themes × Daylight/Midnight retained identical nav crop pixel digests. These hashes refer only to the native selected-Insights navigation bar at 320dp/200% text, not whole-page images. The 91-width sweep additionally exercised actual Focus, Timer and Time caption variants. A narrower 260dp label-only stress case does not establish supported layout quality at that width.

The final merged logs contain all 470 actual semantic checkpoint rows and their summary, plus 12 native crop digests and one width-sweep summary per API. All 471 semantic and 13 visual checkpoint records are exactly equal to the corresponding independently tested isolated candidate checkpoint records per SDK. The counts are repeat observations and four actual JUnit method executions, not hundreds of independent devices.

## Replay

The original targeted fixtures and executable replay scripts are included. Set `FOCUS_TOOLCHAIN` to the pinned SDK35 and Kotlin dependency toolchain (project `tools/bootstrap.py`), `FOCUS_ROBO_QA_HOME` to the previously pinned Robolectric dependency directory with `deps` and instrumented API30/API35 jars under `android`, and `FOCUS_QA_COMPILE_DIR` to a new, fully completed compile output from the intended source. For this correction on the exact merged source set `FOCUS_QA_FIXED=true`. Use a different new absolute `FOCUS_QA_OUTPUT_DIR` per run:

- `bash run.sh 30 35` creates semantic checkpoint logs.
- `bash run-visual.sh 30 35` creates the native crop and width-sweep logs.
- In the included `evidence` directory: `python3 ../compare.py confirmed-base merged-semantic`, `python3 ../compare-visual.py visual-base merged-visual`, and `python3 ../compare-exact-merged.py` compare the bundled locked checkpoints. The latter checks all exact semantic/visual records against the isolated candidate. These scripts fail if a JUnit completion or checkpoint is missing.

The release remains **source-only**. Physical Voice Access spoken activation, TalkBack utterance or duplicate announcement quality, OEM behavior on the Vivo device, physical battery, real signed upgrade and the retail experimental blocker features are outside this gate. No claim of whole-app visual or accessibility conformance follows.
