#!/usr/bin/env bash
set -u
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
D="${FOCUS_QA_OUTPUT_DIR:?provide new absolute output directory}"
[[ "$D" = /* && ! -e "$D" ]] || exit 2
mkdir -p "$D"
cd "$ROOT"
export FOCUS_TOOLCHAIN="${FOCUS_TOOLCHAIN:?provide pinned toolchain root}"
export KOTLIN_CLI_JARS="$FOCUS_TOOLCHAIN/kotlin"
export ANDROID_JAR="$FOCUS_TOOLCHAIN/sdk/platforms/android-35/android.jar"
export JSON_JAR="${JSON_JAR:?provide pinned org.json 20240303 jar}"
# Provide pytest via Python environment; no app or emulator install.
export PYTHONDONTWRITEBYTECODE=1
mkdir -p "$D/host-logs"
: > "$D/host-results.txt"
run(){ name="$1"; shift; if "$@" >"$D/host-logs/$name.log" 2>&1; then printf 'PASS %s\n' "$name"; else code=$?; printf 'FAIL %s (%s)\n' "$name" "$code"; fi >>"$D/host-results.txt"; }
run python python -m pytest -q tests
run sql python tests/core_sql_test.py
run storage-audio python tests/focus_storage_audio_test.py
run query python tests/study_query_benchmark.py
for e in core focus guard theme update update-response focus-audio quiet schedule-stress rule-time-label protection-state motion boundary-preset study-launch-plan session-storage guard-probe; do run "$e" bash "tests/run-$e-tests.sh"; done
run existing-granular bash tests/run-granular-fixtures.sh
run short-form bash tests/run-short-form-proof.sh
run study-browser bash tests/run-study-browser-retry.sh
run usage-lifecycle python tests/repro-usage-lifecycle.py "$PWD" --kotlin "$KOTLIN_CLI_JARS"
run event-routing python tests/repro-event-routing.py app/src/main/java/com/shaanguard/studyfocus/GuardService.kt --kotlin "$KOTLIN_CLI_JARS"
run window-proof python tests/repro-guard-probe-proof.py --source "$PWD" --kotlin "$KOTLIN_CLI_JARS"
run eligibility python tests/guard-retry/eligibility.py --root "$PWD" --kotlin "$KOTLIN_CLI_JARS"
run usage-evidence python tests/guard-retry/usage-evidence.py --root "$PWD" --kotlin "$KOTLIN_CLI_JARS"
run quota-schedule bash tests/guard-retry/run-quota-schedule.sh
run planned-study bash tests/run-planned-study-minutes-tests.sh
run planner-migration python tests/qa-round02/check-planner-migration.py "$PWD"
run quiet-port bash tests/quiet-port/run.sh "$PWD"
run selective-recovery python tests/repro-selective-recovery.py "$PWD" --kotlin "$KOTLIN_CLI_JARS"
run bounded-lease python tests/repro-bounded-lease.py "$PWD" --kotlin "$KOTLIN_CLI_JARS"
run admin-platform bash tests/admin-platform/run.sh "$PWD"
run wake-recovery python tests/guard-wake/repro.py "$PWD" --kotlin "$KOTLIN_CLI_JARS"
cat "$D/host-results.txt"
! grep -q '^FAIL' "$D/host-results.txt"
