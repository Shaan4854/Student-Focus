# Dashboard / focus / insights UX proposal — Student Focus 0.4.4

## Source and evidence boundary

- Reviewed the full 5-page Student-Focus UX Motion Research Plan (text and native Android 11 screenshot proof of the six prior theme styles in daylight/midnight) and the full advanced directive.
- Isolated baseline extracted from supplied `Student-Focus-v0.4.3-Source-QA.zip`, SHA-256 `2d90c521b3e49c21c54f9fe493acb0fb901cb97b28dc24692a10b1355ffa0cff`. No original source, device, GitHub, key, or third-party app modifications.
- All layout/visual assertions below are implementation proposals/verified source wiring, not a physical-screen, touch, TalkBack, smoothness, energy or app-version claim. Native emulator regression requested from the separate QA agent after integration.
- Prior screenshots and source show large decorative Today hero/intro panels, protection lower in several themes, quick launch disconnected from draft timer configuration, and older history/metrics without filters. This motivates compact, study-first layout. It does not prove user frustration or measured performance.

## Changes and rationale (scope)

| Decision | Alternatives considered | Why selected |
| --- | --- | --- |
| One compact Today hierarchy across six themes; retain individual type, palettes, motifs, theme art, orbit character | Six separate large dashboards, or drop all theme art | Prevent control drift and push content below fold without removing their art direction. On narrow/large-text layouts art moves below key controls; normal layouts use a compact side illustration. |
| Protection button near heading uses shared read-only authority model and actual live snapshot | Badge implying every rule enforced; duplicate permission probe | Explicit state, accessible details, direct settings diagnostics; no new permission or enforcement behavior. |
| Real draft plan with subject selector, 15/25/45 choices, exact mode and work/rest/rounds | Always start hard-coded Study countdown; one-tap fake “recommended” start | Today and Focus share validated draft; Start uses that very config. Separate Repeat only offers previous committed plan with ID; current live always wins. |
| One explicit upcoming exam suggestion, dismissible and setting-controlled | Infer productivity or exam readiness; invent personalized plan | Uses only user-chosen exam date, subject, target minutes. Selecting updates draft, never launches or creates history. No suggestion on unknown/empty data. |
| Minimal active session as a calmer body layout only | Hide Android system UI, add kiosk, immersive flags | Keeps shell/navigation, pause/resume/end, protection and explicit sound, plus separate visible restore affordance. No device lock or new background behavior. |
| Active timer uses exact timer id + captured revision, no old wall-clock matching; receipt by archived id | Rebuild every second / use latest journal row | Avoid acting on a replacement session or showing unrelated history. Existing display tick updates only while attached, actually visible and window-focused; coarse checkpoint requested by storage owner only during active visible work. Status uses shared page-boundary callback. |
| Selected preset/accent motion on explicit actions only; direct timer updates, phase cue optional and central motion policy | Replay every page greeting, animate ring every tick | Respect reduced/system motion and battery policy. Haptics route through central setting. No claims of frame rate/power improvement without benchmark. |
| Large font/narrow width: stack critical actions, native mode/subject and exact timing dialogs, manual ±1 minute controls, noninteractive slim gauge/graph plus full-sized day selector | Squeeze controls into fixed-width/dial-only interactions | 48dp minimum action controls by construction with wrapping; exact runtime label and TalkBack behavior pending. |
| Compact focus sound controls; visible play/stop, expandable choices, volume coalescing | Autoplay/BG service/hidden volume | Preserve original local audio gate/lifecycle and explicit user-controlled playback. |
| Insights completion = recorded sessions carrying result Completed / all recorded sessions for previous 7 days; explain other outcomes | Treat study timer as proof of learning; estimate planned adherence | Counts are honest and scoped. Weekly slots are independent repeating templates, not linked to individual sessions; intervention counts have no session association. Next exam is fact only. |
| History filters exact subject, mode and bounded local-date range; bounded 13-row fetch and 12-row page | Huge unbounded list or fuzzy categorization | Native local queries with bound parameters, explicit apply and pagination. Retention caveat and device-time reorder marker. No new data schema. |

## Verification

- `FOCUS_TOOLCHAIN=<pinned 35/2.1.20 tree> bash candidate/tests/run-study-launch-plan-tests.sh` — **3,982 assertions**, all pass. Covers malformed configurations, legacy preset fallback, total work/rest caps, idempotence, mode-specific equality, complete ID-bound last-start config, actual upcoming exam selection and no-data controls.
- `python3 candidate/tests/test_dashboard_contract.py` — **3 static wiring cases passed**, confirming canonical status data, identity-bound operations, visible-only tick and checkpoint wiring, explicit real metrics, no immersive flags. Does not simulate UI.
- Isolated integration snapshot `bash integrate-check.sh` — **Android SDK 35 resource link + Kotlin 2.1.20 full application class compile succeeded twice**, including latest proposed dashboard and then-available timer/protection/motion snapshots. It did not stage, package, sign or execute APK.
- In integrated source+resource snapshot `python3 integration-check/test-root/tests/test_focus_audio.py` — **5 existing PCM and static guard cases passed**, including revised timer id/sequence atomic action checks. PCM baseline data unchanged: quiet rain 8s RMS -23.88 dBFS, peak -10.48 dBFS; pink16s RMS -24.44, peak -10.25; brown16s RMS -24.44, peak -11.55. This confirms data and wiring, not audible/native audio experience.
- Method-scoped unified patch includes source and targeted tests. Plain patch may require chmod +x for new shell script. MainActivity todayPage/themedTodayPage/studyTodayPage region is the only MainActivity ownership; use exact method-block extraction when shell change shifts nearby context. FocusPages planner/addPlanner/addTimetable unchanged.

## Integration checks still required

- Exact combined candidate compile with all agents' final deltas, old suite compatibility (policy hash changes require independently justified updates), exact signed APK and smoke.
- Native six-theme × daylight/midnight, default/draft/active/rest/paused receipt flows, action placement at 320/360dp, font/display size 200%, TalkBack and keyboard/D-pad, orientation restoration, scroll continuity, no clipped timer numerals or primary control, reduced/light/saver motion; no claim from static layout alone.
- Test current timer completion, stale receipt action, plan start and timer action from outside Focus, background/resume/reboot and date/timezone changes against final storage and shell. Test permission revoke/restore messages using actual authority status. Verify exact sound controls' visible scope on native playback/competing audio.
- Actual Android platform state and battery/latency need device validation; no live YouTube/browser tests or measurements made. No new entitlement claim.

