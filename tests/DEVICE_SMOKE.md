# Disposable Android smoke checks

`device-smoke.py` is strictly for a **sterile synthetic AOSP debug/engineering emulator** (no personal data, accounts, other active guard, or managed-device restrictions). Never run this script against a personal phone or a personal emulator. It changes emulator Settings, runs fixture APKs and may grant/revoke the test-only service. A separate explicitly consented migration procedure is required to test upgrades without erasing user/test data.

## Exact candidate selection and safety gates

Every phase requires an explicit APK path, independently expected SHA-256, package (default `com.shaanguard.studyfocus.hardened.lab`), version name and version code. The path may instead be set with `FOCUS_QA_APK`; the expected values may be set with `FOCUS_QA_APK_SHA256`, `FOCUS_QA_VERSION_NAME`, and `FOCUS_QA_VERSION_CODE`. `FOCUS_QA_PACKAGE` is restricted to the four known Student Focus package IDs. The CLI uses SDK `aapt2` to verify the local APK's packaged identity after verifying the hash; provide `--aapt2`, `FOCUS_QA_AAPT2`, or the SDK/toolchain environment. It never defaults to a previous release.

Actual QEMU emulator properties, a synthetic-type serial, a fully booted debug/engineering OS, and explicit `--fresh-disposable` are required before any Android mutation. Do not use Python `-O`, which would disable the original scenario assertions. Installed standalone APK bytes are checked before other phases and during setup after installation (also before clearing). Each pass/fail record carries the exact APK SHA and version and scope `disposable-emulator-smoke-not-migration`. Different artifact or device identities cannot be appended to an existing evidence directory.

### Fresh synthetic setup (destructive, NOT migration)

First boot a disposable AOSP emulator and build the local test-only fixture/probe APKs as described in device-fixture. Use the independently verified candidate hash from its build/QA report, not a guessed filename. Example for exact 0.4.5:

```sh
APK=build/outputs/apk/Student-Focus-Lab-RC-v0.4.5.apk
SHA=a4f8298c0c6fbd0ce72aa3393d6f666b73169e9476aeea1d450490e78d7284f7
AAPT2="$FOCUS_TOOLCHAIN/sdk/build-tools/35.0.0/aapt2"
OUT=build/qa-emulator-fresh-043
python3 tests/device-smoke.py --serial emulator-5554 --fresh-disposable \
  --erase-test-data --phase setup --apk "$APK" --apk-sha256 "$SHA" \
  --version-name 0.4.5 --version-code 11 --aapt2 "$AAPT2" --out "$OUT"
```

**Setup clears Student Focus data on that emulator after verifying its installed APK.** `--erase-test-data` is mandatory in addition to the explicit disposable opt-in. Setup requires a new/empty evidence directory. The candidate and fixture APK verification must pass before the clear. `collect` also requires `--erase-test-data`, because it uninstalls the exact test app after collecting logs. Never add these flags for a migration scenario.

Other original phases remain available: base, offline, timer, rules, settings, insights, showcase, admin, guard, system-settings, themes, ensure-rule. For each, pass the same candidate identity and disposable flag with the chosen phase and matching output folder. A passing fresh smoke or process-restart scenario is not an in-place upgrade/data migration test. These workflows use a test-only fixture and synthetic system settings; they do not validate actual retail YouTube/Instagram, real notification behavior on untested APIs or battery gains.

### Host-only safety regressions

```sh
python3 -m unittest discover -s tests -p 'test_smoke_preflight.py' -v
```

These execute the actual CLI against local fake `adb` and `aapt2` binaries with synthetic fixture bytes and no real device. They exercise mistaken hash/version/package, missing grants, non-emulator/retail identity, wrong installed bytes despite installation-success output, mixed evidence directory, explicit fresh erase and explicitly authorized collect.
