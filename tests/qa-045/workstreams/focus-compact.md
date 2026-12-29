# Student Focus 0.4.5 setup CTA correction — proposed isolated change

## Observed 0.4.4 defect
Verified exact input archive SHA-256 `6fc3d01bc045a3209f96194d9011b1938f0921e14c696638fa38e7ab9bda8cec`; extracted clean baseline/candidate. No edits to current 0.4.4 tree or APK. Inspected actual native montages `044-native-themes-a.png` and `044-native-themes-b.png` plus all twelve matching native tree snapshots. AOSP 11 fixture rendered 640×960 px at density 1.5 and font scale 1 (reported configuration 426×616dp; ~427×640dp raw screen). Native Focus Countdown Start remained a 49dp control when unclipped (74px); however After School and Pop Press daylight/night visible range was only 826..872 (46px/30.67dp). These four screens place the additional ±1-minute row before Start. The native screenshot confirms clipping at scroll content bottom; this is not a claim that the entire button or click is unavailable after scrolling. All other themes' native 1× Start buttons were fully visible, round Orbit/Paper/Koi with little 10px margin.

## Decision and options
**Move Start immediately below its timer readout and ahead of optional extra duration controls, across all themes and sizes.** This creates a stable native reading/touch order (mode, subject, timer, primary action, optional duration adjustment, exact timing, protection); retains current 49dp button sizing, same ring/theme art/readout, same presets and ±1 controls, same timer start method, identity, draft config, protection and recovery. Group optional choices in a vertical container GONE for Stopwatch; avoids extra meaningless spacing. No new permission, schema, callback or media/asset change. Active timer and Settings/Today/Planner untouched.

Alternatives:
- Merely move the ±1 row after Start only in two skins: resolves observed Countdown clipping but leaves common round-theme Pomodoro row overhead and inconsistent order.
- Shrink timer art/gauge or 49dp actions: compromises six personalities, 48dp target, and legibility; rejected.
- Sticky Start footer outside scroll: stronger guarantee on arbitrary short displays, but changes scroll-host identity/focus restoration and reduces editing viewport. Not necessary for this concrete defect; revisit only if runtime evidence warrants.
- Place Start above dial: even shorter, but disconnects primary action from selected timer readout. Current placement preserves visual context.

## Verified projected geometry (not post-patch runtime)
The exact former first-preset top is the new primary insertion point; measured full previous action height across the eight unclipped variants was 74px. `python3 verify-projection.py` reads only the 0.4.4 native fixtures and outputs `geometry-projection.txt`. Predicted bounds all twelve default Countdown variants: round y705..779 (62dp margin to measured y872 viewport bottom); linear y663..737 (90dp margin). Even an additional nominal 15dp Pomodoro-round indicator leaves room in the same regular-font viewport, but this is a design projection only. An extremely short display, long subject, 200% scale, or restored scroll position may still need scrolling. No arbitrary viewport guarantee.

## Checks
- New two static Focus layout tests passed; checks single primary insertion, timer call/label, duration controls preserved, 49dp action helper, ScrollView, active recovery.
- Existing three dashboard contracts passed; five audio/timer safety/static/PCM regressions passed. No timer engine, input data, asset or other source changes.
- SDK35 resource-link + full Kotlin 2.1.20 compile command: `bash compile-check.sh` (no signed APK, emulator, live app, or network). See compile.log for outcome.
- Scoped patch: `focus-compact.patch` SHA256 `949fdd5598f9431bf9a2201d64525aa9ba915fbe9a51c83c511ac6012f6d23d8`.

## Required actual 0.4.5 runtime acceptance
Same viewport/density/native text fixture, top scroll, six themes × Daylight/Midnight, Countdown and Pomodoro (1 & 8 rounds) or at minimum prior four failing captures plus representative round and Signal, Stopwatch group absent. Compare visible Start native bounds >=48dp, tap real action and assess correct selected config. Verify controls still reachable below Start (preset change, stepper ±1, exact minutes/Pomodoro rest/rounds, subject/mode), no accidental start, correct labels, standard and 200% text at narrow/normal displays, optional audio/protection, Pause/Resume/End emergency and exact retention. Native clip/focus-state and accessibility verification still needed; no device or APK was used by this reviewer.
