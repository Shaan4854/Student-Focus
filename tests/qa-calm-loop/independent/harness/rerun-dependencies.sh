#!/usr/bin/env bash
# Input is the exact candidate directory; runs shipped deterministic tests, no connected phone.
set -euo pipefail
root=$(cd "${1:?Pass checkout path}" && pwd); out=${2:?Pass output folder}; mkdir -p "$out"; out=$(cd "$out" && pwd)
k=${KOTLIN_CLI_JARS:?}; a=${ANDROID_JAR:?}; tests="$root/tests"; s="$root/app/src/main/java/com/shaanguard/studyfocus"
run(){ key=$1; shift; echo "START $key"; if "$@" >"$out/$key.log" 2>&1; then echo "PASS $key"; tail -n 1 "$out/$key.log"; else echo "FAIL $key"; tail -10 "$out/$key.log"; return 1; fi; }
run granular bash "$tests/run-granular-fixtures.sh"
run event python3 "$tests/repro-event-routing.py" "$s/GuardService.kt" --kotlin "$k"
run proof python3 "$tests/repro-guard-probe-proof.py" --kotlin "$k"
run usage python3 "$tests/repro-usage-lifecycle.py" "$root" --kotlin "$k"
run schedule bash "$tests/run-schedule-stress-tests.sh"
