#!/usr/bin/env python3
"""Create an explicit source-only public export; not a publish action. No build/output/log/private files."""
import argparse,shutil
from pathlib import Path
p=argparse.ArgumentParser()
p.add_argument('destination')
a=p.parse_args()
root=Path(__file__).resolve().parents[1]
out=Path(a.destination).resolve()
if out.exists() or root == out or root in out.parents:
 raise SystemExit('Use a new destination outside the source checkout.')
out.mkdir(parents=True)
copy_extensions={'.kt','.java','.xml','.txt','.py','.sh','.json','.md','.wav','.webp'}
def copy(src,relative):
 if src.is_file() and not src.is_symlink() and src.suffix in copy_extensions:
  dest=out/relative
  dest.parent.mkdir(exist_ok=True,parents=True);shutil.copyfile(src,dest);shutil.copymode(src,dest)
  # ZIP extraction on Android/Python can erase the POSIX executable bit.
  if src.suffix == '.sh' and src.read_bytes().startswith(b'#!'):
   dest.chmod(0o755)
for rel in ['app/src/main','tools','tests']:
 for f in (root/rel).rglob('*'):
  if any(part.startswith('.') or part in ('__pycache__','build','private','reports') for part in f.relative_to(root).parts):continue
  copy(f,f.relative_to(root))
for name in ('README.md', 'FEATURE_MAP.md'):
 if not (root/name).is_file():
  raise SystemExit('Missing required documentation: ' + name)
 copy(root/name,Path(name))
copy(root/'HARDENING.md',Path('HARDENING.md'))
(out/'.gitignore').write_text('build/\n.focus-build.*/\n../studyfocus-toolchain/\n__pycache__/\n*.apk\n*.keystore\n*.jks\n*.p12\n*.env\n*.pem\n')
print('Exported source-only files:',len(list(x for x in out.rglob('*') if x.is_file())),str(out))
