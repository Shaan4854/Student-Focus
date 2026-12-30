#!/usr/bin/env bash
# Build one requested track for host tests only using the project's pinned, unsigned driver.
# Works with the R17 baseline as well, without changing any of its production source.
set -euo pipefail
P=$(realpath "${1:?source root}"); variant=${2:?variant}; out=${3:?new absolute output directory}
case "$variant" in
 calm-preview) exec bash "$P/tools/compile-only.sh" "$out";;
 lab-candidate|lab) ;;
 *) exit 2;;
esac
t=$(mktemp -d); trap 'rm -f "$t/compile.sh"; rmdir "$t"' EXIT
python3 - "$P" "$t/compile.sh" "$variant" <<'PY'
from pathlib import Path
import sys,shlex
p=Path(sys.argv[1]);variant=sys.argv[3];s=(p/'tools/compile-only.sh').read_text()
def rep(old,new):
 global s
 assert s.count(old)==1, ('Review QA driver', old)
 s=s.replace(old,new)
rep('P=$(cd "$(dirname "$0")/.." && pwd)', 'P='+shlex.quote(str(p)))
rep('"$W/staged" calm-preview',f'"$W/staged" {variant}')
rep('--version-code 2 --version-name 0.4.5-calm.2','--version-code 11 --version-name 0.4.5')
rep('--calm-preview "$B/aapt2"',f'--{variant} "$B/aapt2"')
Path(sys.argv[2]).write_text(s)
PY
bash "$t/compile.sh" "$out"
