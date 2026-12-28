#!/usr/bin/env python3
"""Fetch pinned build dependencies from Google Android and JetBrains/Maven Central. Linux x86-64."""
import hashlib, json, os, shutil, subprocess, sys, tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
T = Path(os.environ.get("FOCUS_TOOLCHAIN", HERE.parent.parent / "studyfocus-toolchain")).resolve()
T.mkdir(exist_ok=True, parents=True)
if sys.platform != 'linux' or os.uname().machine not in ('x86_64','amd64'):
    raise SystemExit("Provided CLI bootstrap is for Linux x86-64; see BUILD.md.")
for spec in json.loads((HERE / "dependencies.lock.json").read_text()):
    dest=T/spec["target"]; dest.parent.mkdir(parents=True,exist_ok=True)
    # Existing SDK install is trusted; fresh installs always verify all downloaded bytes.
    if dest.is_dir() or dest.is_file() and hashlib.sha256(dest.read_bytes()).hexdigest()==spec["sha256"]: continue
    print("Fetching", dest.name, flush=True)
    with tempfile.TemporaryDirectory(dir=T) as td:
        tmp=Path(td); d=tmp/'download'
        subprocess.run(["curl","--fail","--location","--silent","--show-error","--retry","2","--proto","=https",spec["url"],"-o",str(d)],check=True)
        with d.open('rb') as f:
            h=hashlib.sha256()
            for part in iter(lambda:f.read(1024*1024),b''): h.update(part)
        if h.hexdigest()!=spec["sha256"]: raise SystemExit("SHA-256 mismatch: "+spec['url'])
        if spec['url'].endswith('.zip'):
            x=tmp/'tree'; x.mkdir(); subprocess.run(['unzip','-q',str(d),'-d',str(x)],check=True)
            children=list(x.iterdir()); shutil.move(str(children[0] if len(children)==1 else x), str(dest))
        else: os.replace(d,dest)
print("Pinned Android 35 / Kotlin 2.1.20 build toolchain ready:", T)
