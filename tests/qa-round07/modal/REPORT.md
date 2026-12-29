# Student Focus: queued rule saves under nested dialogs

**Bug reproduced on the reviewed baseline, corrected in this source candidate.** Opening a rule's weekday picker and pressing Save within the same batch of queued touch clicks could save the previous draft and dismiss the editor while the weekday picker was still on top. In the fixture an existing enabled rule was being edited, its “Rule enabled” box had been unchecked but not committed. The earlier implementation wrote the change and advanced the saved-rule revision. The issue also reproduced with the time picker, schedule preset, delete confirmation, and optional Usage Access disclosure. This finding concerns the rule editor, not the on-device accuracy of Shorts/Reels recognition.

## Evidence and scope

- Baseline is the exact recovered source of Round 06 commit `510a4c566cafbd9e2d3962212702501c818738a6`, not a claim its rebuilt JAR is byte-identical to a prior build. Baseline MainActivity SHA-256 `c919d6c69f3723981431db6e05e2338cef4403daf72c54c71fad7cb13133df76`; isolated candidate `faa43f8702a00bd55e49b7252faec0980f299ea03b994b8e84202f9ca806e794`. Baseline / candidate compile JARs from this run: `911697a37651633ddb54a7fd0a1f20d361f4eb70352d7b1aa1ade645660b7caa` / `99dc99141c01378a10d21593c141123926228a54fef0c693f46a8ab05719f8b7`. Both linked resource files: `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`.
- Actual compiled MainActivity, views, nested platform dialogs and native SQLite in Robolectric Android framework shadows, API 30 and 35; disposable local fixture data. Tests enter via the real saved-rule row. They bring each control into view, require hit-testable bounds, send normal ACTION_DOWN/ACTION_UP sequences to the *editor dialog at the coordinates of both buttons while the editor is still topmost*, and then drain the main queue. The delayed commits do not use a direct listener invocation on an already covered or detached button. The simulated timing is deliberately adversarial; no claim about frequency on a physical touchscreen.
- In each recorded case, the first queued click opened the child. In the candidate, the second queued click did not write or dismiss the editor. Canceling the child returned to the same draft; an intentional, fresh Save advanced the revision once.

| Per simulated Android API | Round 06 | Corrected candidate |
|---|---|---|
| Unintended commits from five paired touch cases | 5 of 5 (revision +1; editor dismissed) | 0 of 5 (revision unchanged; editor retained) |
| Ordinary time, day, preset, Keep and Delete control checks | 9/9 | 9/9 |
| First-release editor replay safeguards | Historical Round 06 evidence; not newly rerun as a baseline comparator here | 15 ordinary checkpoints and six prior replay hazards absent |
| Inherited rule budget, denied Usage Access, field consent, schedule/DST controls | Not rerun here on baseline | 18/18 |

The paired-event method records 26 baseline assertions confirming the old behavior, not 26 successful feature outcomes. On the candidate it records 36 passed assertions per API including cancel/retry. Across both APIs the candidate ran 8 JUnit method invocations, 156 passing checkpoint labels in total (36 + 9 + 15 + 18 per API). Do not treat checkpoint counts as a success percentage for the app. Four existing Python editor contract tests passed separately. Unsigned compilation, D8, zip alignment, packaged permissions/component checks and archive CRC passed. No signed APK was produced or installed.

## Change, alternatives and recovery

The editor tracks its own currently opened child dialog. Parent Save/Delete and opening another child require that same editor to be active, shown and alive with no still-showing owned child. Normal child Apply/Cancel, fresh Save, and R6 stale/consumed-action protections remain in place. The optional permission disclosure still requires a separate, voluntary Android action; this change grants no permission. The patch adds no timer, debounce window, global input disabling, network, poll, storage migration, extra permission or permanent lock. It retains at most the most recent child for the current draft, not a growing list.

A global delay was rejected because it changes intentional quick input and cannot prove a dialog is still open. A window-focus-only test was rejected because temporary focus changes such as the keyboard can reject valid actions. Revealing identity of the actual child is narrow and independent of timings or screen sizes. No layout or strings changed.

**Not verified:** real Vivo/Android OEM timing, accessibility service or live permission grant, enforcement on retail app windows, actual signed migration, power consumption. The bounded regression covers five app-owned dialogs, not arbitrary stock-system windows or every possible interleaving. No real topics, personal data, logs or third-party software were accessed.

## Replay

Against the untouched Round 06 tree use `tools/compile-only.sh` with the project's pinned toolchain and a **new** absolute compile output directory. From that source root run `patch -p1 --fuzz=0 < /path/to/modal.patch.txt` on an isolated copy for the candidate. This directory's `run.sh` obtains the inherited helper classes from `tests/qa-round06/rule-ui/merged` in `FOCUS_SOURCE`; provide the actual compiled app/staged resources, SDK35/Kotlin 2.1.20 and offline Robolectric 4.15.1 / JUnit runtime with API30/35. Set `FOCUS_QA_COMPILE_DIR`, `FOCUS_TOOLCHAIN`, `FOCUS_ROBO_QA_HOME` (deps/ and android/) and **new absolute** `FOCUS_QA_OUTPUT_DIR`. Use `MODAL_FIXED=false MODAL_QA_METHODS="queuedEditorTaps childDraftFlow" bash run.sh 30 35` on the baseline; on the candidate use `MODAL_FIXED=true MODAL_QA_METHODS="queuedEditorTaps childDraftFlow staleRapidControls draftConsentAndCivilWindows" bash run.sh 30 35`. The branch build guard must remain enabled. This replay does not sign or install an APK.

## Development notes

The first draft of the input fixture reproduced the weekday defect but failed its next fixture setup: a directly seeded later row was not yet visible while already on Rules. The harness now navigates Plan → Rules before opening the row. One intermediate unpublished Kotlin build caught a TimePickerDialog.show() return type mismatch; using the retained actual dialog object fixed compilation before all candidate tests. Neither initial failure is included as a passing result.
