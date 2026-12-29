# Round 05 — bounded resource use, readable layouts and voluntary recovery

Source-only candidate on Round04 commit `ce9b71ce1226ff1ff46b0b3b41379dcb562053a6`. No signed APK, no new version, no release. Continues to inherit the proposed v3 ledger. Existing signed Calm Preview .2 is distinct and must not be uninstalled or overwritten as a workaround.

## Changes reproduced before correction
- Optional Device Admin or settings service failures could crash, appear inactive despite unknown state, or conflate a requested action with confirmed authorization. New tri-state read and explicit action outcome, with stock neutral recovery and local Pause/Resume remaining available without a grant. Exact synthetic Platform+UI callback tests: 34/61 to 61/61. No new policies, permissions or forced persistence.
- Reduced motion and cancel paths previously allocated a property animator that NativeMotion did not own. Cancellation now targets owned animation only. Motion tests 15/22 to 22/22 on each simulated API30/35.
- Forty canceled/trimmed decoded scene-art requests previously left forty pending main-queue callbacks capturing native bitmaps (2,822,400 summed logical bitmap allocation bytes under deliberately paused Looper). Now ready results remain in the bounded queue until one coalesced delivery; canceled results release direct references. Tests found zero such callbacks/retained direct bitmap fields after cancellation. Visible latest and sibling asset deliveries are preserved.
- All 30 legal theme/sample keys fit; same-key target cap deliberately remains 32, with a placeholder until normal visibility re-entry in an artificial saturation case. No unbounded retry.
- Large text: adaptive visible short navigation labels only when required, complete accessibility names retained; intact word headings, reorganized chronological weekdays, concise visual subject hint. Prior measured word-disruption issues 47/105 API30, 26/105 API35; isolated final and merged final zero. Wider isolated layout matrix 1,356/1,356 passed. Normal-size matched Rules bitmaps unchanged.

## Frozen build and scope
Exact integrated source compiled successfully with pinned SDK35 AAPT/Kotlin/D8/zipalign and verified packaged manifest/ZIP CRC. JAR SHA256 1b8a704e619614f15fd4611d975a49422cc5d48610b00703c5fc81197712a233; resources SHA256 33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089. Internal unsigned comparison artifact was NOT released.

On exact merged Native/JVM Robolectric API30 and API35: per API 180 structural/semantic checks, 105 visual checks, 22 existing flows, two negative controls and 12 new voluntary-recovery checks passed. No real OS permissions granted, no physical handset, real retail-app accessibility observations, battery or actual frame-timing measurements. Tests simulate service conditions and use synthetic fixtures, not user data. Full underlying isolated reports and replay sources in subdirectories. No actual Android 15 migration test. No verified experimental feature coverage increase claimed.

## Decision log
- Reveal unknown versus inactive explicitly rather than optimistic status or aggressive querying; neutral stock settings rather than forced grant.
- Only cancel owned animators rather than blanket View.animate allocation; preserve static appearance, user Preferences and existing finite animations.
- Hold completed bitmap work in existing bounded queue rather than unbounded Handler closures or recycling live assets. No extra threads/polling; retain quality and reversible normal visibility recovery.
- Prefer measured adaptive wording and responsive grouping over smaller font, scroll-only access or a globally altered layout. Full accessibility labels remain unchanged.
- No new blocker signals, no extra privileges, no changes to retail UI matching beyond previous Round04. Need actual Vivo test to determine observed failures. Preserve clean-room behavioral reference scope.

Exact merged resource rerun: 14/14 native-shadow JUnit invocations, including 44/44 motion assertions across APIs and all eight scene test invocations. No overlay JAR was used; current source hashes matched the independently validated patches. All latest visible-delivery, 30-key cap, synthetic saturation and canceled-callback cases passed.

All 35 named merged host gate groups passed (including the earlier routing, quota, planner migration, Quiet rule ownership and liveness lease regressions, plus new admin adapter). Python 94 passed + one historical optional skip. See host-suite-results.txt. Tests and reports are public-source reproducibility materials, not a signed distribution.
