# Offline Android build

> **Source-only branch: all legacy signed variants refuse before signing preparation. The remaining signing instructions describe prior releases, not a procedure to sign this candidate.** See [compile-only and forward recovery gate](SOURCE-ONLY-QA.md).

**Historical release reference:** the standalone `calm-preview` track details are recorded in [Calm Preview](CALM-PREVIEW.md). The original and Lab RC signer checks below are retained for future reviewed release work.
The former **Student Focus Lab RC** signed build command was `FOCUS_VARIANT=lab-candidate bash tools/build.sh` (also the default). It deliberately refuses here. Use FOCUS_TOOLCHAIN to point at the toolchain containing the existing Lab RC signer, or provide the matching owner-controlled key as described below. Output is `build/outputs/apk/Student-Focus-Lab-RC-v0.4.5.apk`, version 0.4.5 / code 11, install ID `com.shaanguard.studyfocus.hardened.lab`. It has no Internet permission and no release checks. Verify using `python3 tests/verify_packaged_platform.py --lab-candidate ../studyfocus-toolchain/sdk/build-tools/35.0.0/aapt2 build/outputs/apk/Student-Focus-Lab-RC-v0.4.5.apk`. Original, Themes and prior Lab installs are different signing tracks. Building those tracks requires the matching private owner-controlled signer; the script refuses a mismatched certificate.

Native Android SDK app, minSdk 26 (Android 8), targetSdk 35 (Android 15). No game client/APK materials are used. Released package contains Kotlin stdlib; no third-party UI or analytics SDKs. Host tools and signing credentials stay outside the source directory.

## Linux x86-64 from clean checkout
You need JDK 17 or 21 (including jdk.compiler and keytool), Python 3.9+, Bash, curl, zip and unzip. For SDK licensing review the [Android SDK terms](https://developer.android.com/studio/terms) before installing. For internal QA only:
```sh
python3 tools/bootstrap.py
bash tools/compile-only.sh /new/absolute/qa-directory
```
The bootstrap downloads SDK 35 platform rev 2 + build-tools 35.0.0 from Google and D8 8.9.35 (for Kotlin 2.1-compatible metadata), Kotlin 2.1.20 compiler, stdlib and compiler dependencies from Maven Central. Exact HTTPS URLs and SHA-256 digests: `dependencies.lock.json`. Default sibling folder: `../studyfocus-toolchain`; set `FOCUS_TOOLCHAIN` to use another. For pre-installed toolchains set `ANDROID_SDK_ROOT` and `KOTLIN_LIB_DIR` instead. No Kotlin compiler/runtime is fetched when building if already bootstrapped.

Artifact: `build/outputs/apk/Student-Focus-Lab-RC-v0.4.5.apk`. Linker resolves and compiles native resources, generates R, runs Kotlin/JVM + D8, aligns APK, and signs + verifies it. This is an optimized non-debuggable sideload build; it does **not** imply store approval. Only install APKs you trust.

## Historical signing and updates (not executable on this source-only branch)
The recovered 0.2.2 source archive does not contain the previous private signing key, and the original development environment has been reset. **By default this 0.4.5 build is a separate offline Lab RC**: launcher label `Student Focus Lab RC`, install ID `com.shaanguard.studyfocus.hardened.lab`, with its own independent local data and permission grants. Do not uninstall an old Student Focus installation to install the preview. It is an in-place update only for existing matching 0.4.1, 0.4.2, 0.4.3 or 0.4.4 Lab RC installs; other packages are separate and data/rules do not migrate across package IDs.

The build uses a temporary staging tree so the original Kotlin namespace and canonical source stay intact. It expands every declared component to its original fully qualified class name, uses distinct package-specific labels and shortcut action, and prevents preview rules from targeting any of the known Student Focus installations. These changes do not edit phone-wide settings.

The default build requires the established 0.4.1/0.4.2/0.4.3/0.4.4 Lab RC candidate signing identity, **not a publisher identity**, and never creates a replacement. An APK built on a new machine with a different signer will not update this test installation. Keep the existing key private for an upgrade; uninstalling the old app deletes local settings/history. For distribution use an owner-controlled key and set `FOCUS_KEYSTORE`, `FOCUS_KEY_ALIAS` and `FOCUS_KEY_PASS` in your local environment (key and store use same password). Do not commit private keys, passwords, or device data. Update `--version-code` / `--version-name` in build.sh before each future release.


### Historical in-place original release workflow (requires separate reviewed release branch)
Use the original certificate fingerprint `e1a892d8d73b0bb349867e8ac735e54f7619424759edc14916e7a84dc72f217c`. Never send a private key or password through chat. On an owner-controlled build machine with the key already present, set the environment locally:

```sh
# Enter the signing secret privately in your terminal; do not save it to shell history.
read -rs -p 'Owner-controlled signing password: ' FOCUS_KEY_PASS; echo
export FOCUS_KEY_PASS
FOCUS_VARIANT=original FOCUS_KEYSTORE=/secure/path/to/existing.p12 FOCUS_KEY_ALIAS=focus ./tools/build.sh
unset FOCUS_KEY_PASS
```

The original mode signs `Student-Focus-v0.4.5.apk` and refuses delivery if its certificate fingerprint differs from the original one. Keep the current app and its data; original mode is not available here because the original private key was not recovered. Rebuilding a preview requires retaining its private test key or issuing a new separate preview, not replacing it silently.

### Preserve the preview signer for subsequent signed updates
For continuing preview releases, use one owner-controlled signing identity on a trusted build machine and retain it outside the repository:
1. Keep the password-protected PKCS#12 keystore in encrypted, access-controlled storage; keep its password in a password manager, not in source, logs, GitHub issues, CI output or chat.
2. Keep an encrypted offline backup and record its public certificate SHA-256 separately. Verify that fingerprint and the resulting signed APK before every release.
3. Set the same keystore and alias on later preview builds using the environment variables above. Android, not the GitHub updater, enforces APK signature continuity; the checker only discovers allowlisted releases.
4. Do not assume cloud build storage persists. The present test key is held only in the isolated build environment, excluded from public source and APK assets. If that environment is discarded before an authorized encrypted backup is secured, this exact preview signing identity may be lost again. A user-owned release key must be established before promising durable production updates. Do not delete an existing installation to work around a signing mismatch.
