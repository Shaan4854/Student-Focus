# R54: one export tap, one document picker

On Insights → Export study records, a rapid double activation could ask Android to open its document picker twice before the activity paused. A queued activation could also ask for a picker after the student had switched tabs or left the activity. The observed failure is an **extra picker request**; it is not proof that any student's file was written or any information leaked. The existing export still requires a result from the system picker.

## Narrow fix

Only the attached, current Insights page of a resumed, non-finishing activity can launch its export picker. A transient flag is set **before** handing the intent to Android. Another activation during that handoff is ignored. A returning export result, a new foreground visit, or a synchronous launch exception clears the flag. The user can cancel and immediately try again. An interrupted handoff does not permanently disable export. The flag does not store a URI, document, study history, wall-clock timeout or saved consent.

The returning result handler still accepts a legitimate selection following Activity recreation, validates the scheme, creates the archive, writes off the main thread, and reports the provider's result as before. It doesn't require a visible Insights page while Android delivers a result. No changes to permissions, storage schema, retention, settings, network, blocking, timers or background work. No extra task, timer, polling or provider access was introduced.

Alternatives rejected: a fixed cooldown would unnecessarily delay a deliberate retry and does not distinguish a detached view; persisting a pending lock could leave export blocked after a lost result. The fix is scoped to launch eligibility and same-handoff duplicates, not serializing all exports across multiple Activities or processes. It does not make provider writes atomic or cancel a write already explicitly authorized.

## Matched functional cases

Same compiled app entry points and disposable fixtures on API 30/35 × en-US/hi-IN. Actual native Android widgets from the app with Robolectric's Activity/intent routing; native SQLite. Two taps and late dispatches are modeled; these are not physical timing or frequency measurements. Requested Activity intents are recorded; a real external picker is **not** installed. Completed/canceled results use the real MainActivity callback and a controlled in-memory output stream. Only fictitious records are used.

1. Queue two activations before an Android pause; assert one CREATE_DOCUMENT / OPENABLE / application/json launch with the expected filename and request code.
2. Retain the previous Insights action, navigate away, deliver it, and verify that only a fresh Insights action may request a picker.
3. Pause/stop, send a late activation, resume; only a new foreground tap works.
4. Cancel with a synthetic content URI: no destination bytes; history, live timer, timetable and exam plan remain intact. Explicit retry exports the confirmed finished data, not live timer or private preferences.
5. Recreate the Activity while awaiting the result; deliver the chosen URI to the restored owner and verify the expected JSON, without automatically opening another picker.
6. A result without a file does not disable the next explicit tap.
7. Stop and return without delivering any result; a new foreground visit can start another export without losing the ledger.

Replay: prepare a clean unsigned build with tools/compile-only.sh. Set FOCUS_QA_COMPILE_DIR, FOCUS_TOOLCHAIN and FOCUS_ROBO_QA_HOME; run bash tests/qa-round54/run-framework.sh with FOCUS_QA_LOCALE=en-rUS or hi-rIN and new absolute FOCUS_QA_OUTPUT_DIRs. Use the identical fixture against R53 and R54. See matched-results.txt for actual checks.

Limitations: OS document-provider UI, actual process death, physical touch and accessibility event dispatch, split-window resumption, provider persistence and real Vivo behavior remain unverified. Email, network public export, filesystem enumeration and private device logs were neither needed nor accessed. Source-only candidate, no signed APK or installation. To roll back, restore the two Kotlin files from R53 and remove tests/qa-round54; no user-data migration or deletion.
