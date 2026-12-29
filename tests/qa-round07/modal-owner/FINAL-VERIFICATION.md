# Final Round 07: nested rule editor ownership

**Result:** All 10 focused native-framework test invocations passed on the exact integrated follow-on source, on two simulated Android APIs. Both premature writes and orphaned delete confirmations were absent in the covered paths.

**Before-and-after:** With the exact Round 06 source, two correctly routed touches queued while the editor was still visible (open child, then Save) prematurely committed an unconfirmed rule in all five tested dialog cases per API. The initial Round 07 candidate prevented those writes but parent Cancel still left five children behind per API. Cancel itself never deleted a row; a separately confirmed tap in the leftover Delete dialog could. The final version makes the Cancel actually retire its child. If dismissal cleanup is deliberately suppressed in a defensive test, that remaining confirmation has no authority to mutate a retired owner's rule. The user's system permission and ability to leave the screen were never disabled.

| Final method | API30 | API35 |
|---|---:|---:|
| Parent Cancel + five owned child types; synthetic missed clean-up fallback; fresh and standalone explicit deletion | 29/29 | 29/29 |
| Two queued taps before the child exists; no stale Save and one fresh Save after Cancel | 36/36 | 36/36 |
| Ordinary single-action time/day/preset/Keep/Delete | 9/9 | 9/9 |
| Inherited voluntary recovery and earlier stale editor controls | 15/15; 6 stale-control hazards absent | 15/15; 6 stale-control hazards absent |
| Inherited permission/consent/budget and civil schedule controls | 18/18 | 18/18 |

Totals: **214 passing checkpoint labels**, 10/10 JUnit invocations plus the separately labeled six inherited replay hazard comparators per API. Counts are labels in bounded tests, not device coverage or a success rate.

- Integrated production MainActivity SHA256: `76a0ce71c6ec50d64964ffd6bac7243d9bf608199bce0d6b0db746e5761a0af7`
- Integrated app.jar SHA256: `dc43404a962f16e5c69cadb77fc5d22b1e723bc7af7db8f28921dece6f4dab48`
- Linked resources SHA256: `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`
- Exact Java test fixture SHA256: `c72b63858a04f9044f42d6da508c8ff5a5326660e6a2315752972e7c6d805d6c`

**Replay:** Set `FOCUS_SOURCE` to the integrated source, `FOCUS_QA_COMPILE_DIR` to its exact unsigned compile output, `FOCUS_TOOLCHAIN` to the pinned SDK35/Kotlin 2.1.20 home, `FOCUS_ROBO_QA_HOME` to the Robolectric 4.15.1/JUnit offline fixture (deps/ and android/), and `FOCUS_QA_OUTPUT_DIR` to a new absolute directory. Run:
```sh
CLOSE_CHILD=true MODAL_FIXED=true MODAL_QA_METHODS='parentCancelOwnership queuedEditorTaps childDraftFlow staleRapidControls draftConsentAndCivilWindows' bash run.sh 30 35
```
The earlier pre-follow-on candidate uses `CLOSE_CHILD=false MODAL_FIXED=true`; the Round 06 baseline uses `MODAL_FIXED=false` for queuedEditorTaps. Android/framework/SQLite behavior is simulated, not a physical Android install or real accessibility/multitouch/retail/blocking test. No signing material or user data is included. Global touch locking, arbitrary debouncing, extra permission, polling, and any database migration were deliberately avoided.
