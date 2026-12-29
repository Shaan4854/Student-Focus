# Source-only QA and future release gate

This is an unreleased branch. Running the historical `tools/build.sh` (any variant) intentionally exits 78 before it touches signing material or prepares an output. The current source inherits a proposed same-file SQLite v2→v3 migration and the historical release metadata cannot identify a new artifact. Continue using the delivered signed Calm Preview .2 until a validated successor exists. Do not uninstall or downgrade an existing app.

## Internal compile-only comparison

After installing the pinned toolchain documented in BUILD.md, run:

```sh
FOCUS_TOOLCHAIN=/path/to/studyfocus-toolchain bash tools/compile-only.sh /new/absolute/qa-directory
```

The new directory must not exist in advance. The script stages only the Calm Preview variant, compiles native resources/Kotlin/D8, checks permissions, component declarations, archive and alignment, and outputs an explicitly unsigned, **not installable or distributable** artifact. Old version/code is used only for comparison in this internal QA. It never reads a key, signs or publishes. The linked resources and app.jar are suitable for host QA. Neither compile success nor use of the script verifies physical-device compatibility.

## Before a real release

- Select the explicit intended package track, versionName and a strictly higher versionCode. Do not reuse .2 or Lab 0.4.5; exact signed binary hash and certificate must be recorded. Signed candidates require reviewed release authorization, not an environment bypass of the source-only gate.
- Use only the established matching publisher-controlled signing identity. Do not recreate a lost key or send keys/passwords in chat, logs, CI, source or APK. Historical signer checks must remain when restoring an approved release process.
- Rehearse a same-package/same-signer upgrade from the actual previously delivered .2 on **expendable synthetic data**. Seed a paused timer, completed journal row, exam plan, timetable, appearance and a harmless enabled rule. Verify reopening, resume and exactly-one completion, legacy rows/rules retained, voluntary recovery and no data loss. Verify a failed migration rolls back safely.
- The v3 ledger is retained in the same database file. Success upgrading is not proof of downgrade compatibility. The old v2 helper lacks a downgrade override; a forward recovery build that retains v3 and increases versionCode is required. Never clear app data or assume the archival JSON export can restore it.
- Confirm actual Android runtime behavior, then separately label all remaining Vivo/retail-app, battery and accessibility uncertainties. No signing or physical migration is implied by these source-only gates.
