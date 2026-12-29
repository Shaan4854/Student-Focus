# Round 05 | Optional Device Admin and recovery truth

Base: `feature/reliability-round04-candidate`, ce9b71ce1226ff1ff46b0b3b41379dcb562053a6. This is source-only QA, no handset settings or signing.

## Changes driven by reproducible failures

- The actual prior Platform adapter could throw on service lookup, feature query, admin-state query, removal and Settings launch failures. Several queries caught only SecurityException. A missing/unreadable admin state collapsed to inactive. Revised state is ACTIVE, INACTIVE or UNAVAILABLE; only a successful exact-own-component read establishes active/inactive. Runtime exceptions leave state unavailable, and an active component remains eligible for recovery even if an unrelated feature lookup fails.
- Android's stock prompt opening is not a grant. Admin action outcomes now distinguish PROMPT_OPENED, ALREADY_ACTIVE, REMOVAL_REQUESTED, ALREADY_INACTIVE and UNAVAILABLE. The action re-reads the same component at click time; it does not trust the dialog's older state. An asynchronous removal request does not assert completion; the UI re-reads Android rather than claiming success. Unknown state offers only stock Android settings review. No admin policy or new privilege is added.
- A user with no local consent could only reach Accessibility settings through an Agree action, which opted into protection. A neutral Android settings button now offers direct review/revocation without writing consent, enabling protection or changing pause. Dedicated explicit Agree remains required for local protection; Android still independently controls grants.
- The Settings page hid the existing local Pause control when Accessibility was denied/unverified, although opt-in and rules may persist. Keep Pause available whenever protection has been opted into and enabled. No enforcement is enabled by Pause; local opt-out and immediate recovery remain available.

No device owner, package hiding, lock, permission circumvention, forced persistence, automatic grant, new background work, or change to GuardService enforcement. Existing exact-component Accessibility evidence, load revision, current overlay and generation gates passed the new adapter tests and were left intact.

## Verified host evidence

| Scope | Prior | Revised |
|---|---:|---:|
| Full production Platform, ProtectionStatus, Core and ProtectionState with synthetic Android services; exact extracted admin/disclosure dialog callbacks | 34/61 | 61/61 |
| Existing production protection-state and lifecycle contracts | unchanged | 1062 passed |
| Existing Python source/integration regression suite | unchanged except deliberate hashes | 94 passed; 1 optional skip |

The prior 27 failures include runtime service errors, unknown admin collapse, conflated prompt/request/no-op results, missing neutral recovery and hidden pause. Positive controls check exact current variant vs other admin and older accessibility variant, confirmed native selection vs binding, conflicting/revoked/missing permission evidence, local consent and opt-out, stale rule generation/revision and detached overlay, unavailable usage, focus-only work/break and stale callbacks. The tests execute actual full production Platform/ProtectionStatus/Core/ProtectionState; the UI shell extracts the two real dialog bodies with mocked buttons and verifies the existing pause visibility policy. They are JVM fixtures, not Android UI, real Binder failures, or a real device.

Repro:
```sh
KOTLIN_CLI_JARS=/path/to/kotlin tests/admin-platform/run.sh
KOTLIN_CLI_JARS=/path/to/kotlin tests/admin-platform/run.sh /path/to/prior/source
KOTLIN_CLI_JARS=/path/to/kotlin sh tests/run-protection-state-tests.sh
python3 -m unittest discover -s tests -p 'test_*.py'
```
Only the three intentionally changed Platform method hashes were updated; existing privilege/policy/schema checks stay pinned.

## Physical-device acceptance still pending

1. Verify the exact installed package/version. Open Settings → Device Admin without granting anything. If Android reports inactive, the explicit Continue action must open the system-owned prompt, not silently activate. Decline and re-check. If supported and desired on a disposable fixture only, voluntarily accept; then re-open and inspect positive evidence.
2. Confirm a true Android admin grant is not claimed to keep Accessibility alive. Check optional deactivation request: UI must distinguish request from actual Android status. Native Settings must always remain reachable; do not disable Android safeguards. Do not test on the user's live handset without authorization.
3. With local opt-in off and an existing Android Accessibility selection, use Accessibility → Android settings neutral path. No local consent/enabled change. Review or revoke in native settings only if desired. If Settings cannot launch, read native manual recovery help.
4. With protection enabled, verify Pause remains visible during unavailable/revoked access. Use local opt-out and Pause without re-granting anything. With a harmless configured app, distinguish saved/ready/scheduled/unknown state from current attachment. Verify Settings, Home and essential controls remain usable.
5. Test normal return from Android Settings, deactivation delayed by OS, missing optional services, process restart and restore. Report only exact build, grant status and outcome. Never assume OEM-specific settings paths or state from the host results.

Official references: [DevicePolicyManager](https://developer.android.com/reference/android/app/admin/DevicePolicyManager), [Settings](https://developer.android.com/reference/android/provider/Settings), [AccessibilityManager](https://developer.android.com/reference/android/view/accessibility/AccessibilityManager). No physical-device admin, permissions, live blocking or battery guarantees claimed.
