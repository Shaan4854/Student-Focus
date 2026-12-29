# Student Focus Calm Preview

> **Source-only branch: the historical .2 identity below is only a reference to the delivered APK. The current code changes the ledger schema and cannot be rebuilt as .2; all signed variants are disabled.** See [compile-only and forward recovery gate](SOURCE-ONLY-QA.md).

This is an independent, offline sideload build for trying the calmer Today screen. The **Lab RC** package and certificate cannot be replaced by this track. It is not a Play Store build, official Regain client or claim of physical-device qualification.

| Field | Calm Preview |
|---|---|
| App label | Student Focus Calm Preview |
| Install ID | `com.shaanguard.studyfocus.calm.preview.lab` |
| Version | `0.4.5-calm.2`, versionCode 2 |
| Certificate SHA-256 | `8f6e72ca84708f0f217a449604f9f142562b5e9339a7d307b8d5936c796f7410` |
| Minimum / target SDK | 26 / 35 |
| Network permissions | None |
| Other manifest permissions | Usage statistics and notification-policy access, each optional and controlled by Android |

The test signing key is private, is not bundled here, and is distinct from the Lab RC key. This build script never creates a replacement for either identity. Build output is reproducible from the pinned dependencies and source; the same signed install track additionally requires continued custody of this **exact** preview signing key. Cloud scratch is not a durable key backup. Keep an access-controlled encrypted backup of any long-lived distribution key under the publisher's control. Do not send passwords or signing keys in chat or commit them.

## For an existing Lab RC user

1. Keep the old app installed. A different package starts with its **own** empty data and permissions. Installing this preview does not import previous rules, history, settings or active sessions.
2. Open **Student Focus Calm Preview**. You can try the timer and dashboard without enabling Accessibility, Usage Access, DND or Device Admin. Do not enable multiple Student Focus guards during a blocking test.
3. If you choose to test blocking, select a harmless, nonessential app and explicitly grant only the relevant access to **Student Focus Calm Preview · app rules**. Use the per-install protection diagnostics. Android settings and recovery remain under your control. Device Admin is optional uninstall friction, not needed for blocking and cannot keep Accessibility enabled.
4. To remove only this preview, end any session you want to save, revoke any optional grants (deactivate the preview's admin if you enabled it) through normal Android settings, then uninstall **Calm Preview**. This removes only the preview's local data. Do not uninstall Lab RC to troubleshoot signing.

The existing Lab RC study export is a readable partial journal, not an importable system backup. Never depend on a different package having your old data. No planned migration or in-place Lab RC upgrade is implied.

## Historical delivered .2 package build/check (not a current release instruction)

Use the pinned SDK/Kotlin bootstrap described in [BUILD.md](BUILD.md). The earlier .2 release procedure on an authorized host is reproduced as a historical reference only. Do not execute it on this source-only branch:

```sh
FOCUS_VARIANT=calm-preview bash tools/build.sh
APK=build/outputs/apk/Student-Focus-Calm-Preview-0.4.5-calm.2.apk
B="$FOCUS_TOOLCHAIN/sdk/build-tools/35.0.0"
"$B/apksigner" verify --verbose --print-certs "$APK"
"$B/zipalign" -c -P 16 4 "$APK"
python3 tests/verify_packaged_platform.py --calm-preview "$B/aapt2" "$APK"
```

A publisher-controlled re-build may supply the established preview signer through the documented `FOCUS_KEYSTORE`, `FOCUS_KEY_ALIAS` and `FOCUS_KEY_PASS` interface. The script compares the signed output with the preview fingerprint. A different developer cannot sign an update for this package using their own key; for their own independent distribution they must choose a new identity/label and make its status explicit.

Staging retains fully qualified component class names and separate action and labels. Generated variants mark all known Student Focus package IDs as ineligible blocking targets. The preview has no Internet permission, no automatic updater, no shared UID, no shared provider authority, no new manifest privileges, and does not silently enable access. The candidate's source and host test evidence are not a guarantee that selective blocking works on retail apps or on a specific device.
