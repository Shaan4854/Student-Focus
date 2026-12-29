# Student Focus | Round 05 final merged UI and permission-recovery verification

This is a source-only integrated candidate with layout, optional admin recovery and rendering/motion changes. Exact frozen compiled inputs:
- app.jar SHA-256 `1b8a704e619614f15fd4611d975a49422cc5d48610b00703c5fc81197712a233`
- linked resources SHA-256 `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`

No signing or installation. All observations below use actual merged Activity/JVM native Views and simulated Android framework services (Robolectric 4.15.1), API30 and API35. Synthetic records only. The wider 1,356-check accessibility matrix was performed on the isolated layout candidate; the following **separate narrower checks were rerun on the actual final merged jar**.

## Exact merged rerun

| Check | API30 | API35 |
|---|---:|---:|
| Six-theme large-text/representative normal structural semantics | 180/180 | 180/180 |
| Whole-word visual checks, 320dp viewport | 105/105, no issues | 105/105, no issues |
| Established Calm Today / Focus / Plan / Insights flows | 22/22 | 22/22 |
| Future-schema and saved-rule/no-grant negative controls | 2/2 | 2/2 |
| Actual Settings voluntary recovery interaction | 12/12 | 12/12 |

All ten targeted JUnit/method invocations passed. Counts are fixture assertions rather than independent device experiments.

- Adaptive tab labels, unchanged full accessibility names/selected state, 48dp hit bounds, intact heading words, chronological weekday controls, and History optional subject semantics remain intact after the merge. Actual native view merged screenshots were inspected. 
- Existing one-tap configured timer, pause/recreation/resume, exactly-one journal row, explicit plan suggestions, and accessible history are preserved in the flow test. Unknown future v4 ledger still refuses unsafe timer action and preserves its synthetic row; a saved rule without Android grant does not show active blocking.
- From actual Settings, the optional Device Admin recovery dialog reported Off or Unverified, never unearned active status. Its native Android security/settings action and the neutral Accessibility settings review dispatched stock settings intents within the simulation. Neither changed local consent, enablement or pause. No OS permission was granted or revoked.
- With a deliberately synthetic saved local opt-in but still no real service permission, actual Settings retained the local Pause control. Pause stored a future deadline and Resume cleared it. The configured synthetic rule's identity and enabled state stayed unchanged, and live blocking was not falsely reported.

## Limitations
The JVM models do not verify Android's actual settings launch, OEM authorization, Deactivation completing, TalkBack/IME, real usage/Accessibility callback delivery, selective retail app UI, exact signed update/data migration, physical Vivo Y28 5G Android15 behavior or battery. No claim of production readiness or universal feature success. These tests are development evidence for the exact unsigned source candidate only.

Attached replay includes the new merged recovery fixture and the paired previously verified layout/flow helpers. Existing adaptive before/after evidence and the wider isolated matrix are separately preserved; use both with the stated boundaries.
