# Reliability regression suites

These tests exercise genuine production policy or source wiring with local synthetic fixtures. They do not prove the Android service as a whole, retail app layouts, physical device battery usage, or exact notification behavior.

## Run all checks with the pinned host compiler and SDK

From the source checkout, point `FOCUS_TOOLCHAIN` at the bootstrapped toolchain (see tools/BUILD.md). The optional host-only JSON parser test also needs the pinned org.json 20240303 jar, SHA-256 `3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed`.

```sh
export FOCUS_TOOLCHAIN=/path/to/studyfocus-toolchain
export ANDROID_JAR="$FOCUS_TOOLCHAIN/sdk/platforms/android-35/android.jar"
export KOTLIN_CLI_JARS="$FOCUS_TOOLCHAIN/kotlin"
export JSON_JAR=/path/to/json-20240303.jar
python3 -m unittest discover -s tests -p 'test_*.py' -v
python3 tests/core_sql_test.py
python3 tests/focus_storage_audio_test.py
python3 tests/study_query_benchmark.py
for suite in core focus guard theme update update-response focus-audio quiet schedule-stress rule-time-label; do
  bash "tests/run-$suite-tests.sh" || exit 1
done
bash tests/run-granular-fixtures.sh
python3 tests/repro-usage-lifecycle.py
```

The usage extraction fixture reproduces the real guard's private cache methods and global pause branch with deterministic synthetic system stubs; an older source root can be passed as its first positional argument if comparing releases. The calendar-label harness extracts the exact production formatter and substitutes a fixed daylight-saving date only; it can likewise take an alternate source root. BrowserFieldProofAudit is part of the existing synthetic-tree runner and fails the process on any mismatch. ScheduleStress is an independent elapsed-minute oracle across ten civil time zones.

The optional old-theme byte-identical comparison is intentionally skipped without a supplied matching previous-source archive; release changes are separately audited in the scoped policy fingerprints. The regular theme/recovery/privilege gates are not skipped.

Actual signed APK verification is separate from the source regression:
```sh
APK=build/outputs/apk/Student-Focus-Lab-RC-v0.4.3.apk
B="$FOCUS_TOOLCHAIN/sdk/build-tools/35.0.0"
python3 tests/verify_packaged_platform.py --lab-candidate "$B/aapt2" "$APK"
"$B/apksigner" verify --verbose --print-certs "$APK"
"$B/zipalign" -c -P 16 4 "$APK"
```
