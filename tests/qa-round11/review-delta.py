#!/usr/bin/env python3
"""Inspect tracked application payload only. Matching the known R10 and narrowly reviewed diff
is not a runtime or behavioral compatibility claim. Provide the exact two source directories."""
from pathlib import Path
import argparse, hashlib
p=argparse.ArgumentParser();p.add_argument('r10',type=Path);p.add_argument('candidate',type=Path);a=p.parse_args()
def sha(f):return hashlib.sha256(f.read_bytes()).hexdigest()
def files(b):return {f.relative_to(b).as_posix():sha(f) for f in (b/'app').rglob('*') if f.is_file()}
old,new=files(a.r10),files(a.candidate)
D='app/src/main/java/com/shaanguard/studyfocus/'
expected={D+i for i in ['GuardPause.kt','GuardService.kt','MainActivity.kt','ProtectionStatus.kt']}
delta={k for k in old.keys()|new.keys() if old.get(k)!=new.get(k)};assert delta==expected,delta
def oldfile(n):return (a.r10/(D+n)).read_text()
guard=oldfile('GuardService.kt')
for x,y in [('GuardEdges.pauseLeft(store.prefs.getLong("pause_until_wall",0L),wall)','GuardEdges.pauseLeft(GuardPause.until(this,store.prefs,wall,nowMono),wall)'),('store.prefs.edit().putLong("pause_until_wall",System.currentTimeMillis()+300_000L).apply()','GuardPause.start(this,store.prefs,300_000L)')]:
 assert guard.count(x)==1;guard=guard.replace(x,y)
assert (a.candidate/(D+'GuardService.kt')).read_text()==guard
print(f"PASS: {len(old)-3} original app files byte-identical; three changed, one added. GuardService differs only at the reviewed pause getter/setter. All permission, admin, package/resource, analytics and app-selection policy files untouched.")
