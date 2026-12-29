#!/usr/bin/env python3
"""Compare only actual native-view checkpoints emitted by both runs. Fail if
caption, size, selected state, tested scenario or old full-label semantics drift."""
from pathlib import Path
import sys,collections
if len(sys.argv)!=3:sys.exit("usage: compare.py <baseline-output> <candidate-output>")
full=("Today","Rules","Focus","Plan","Insights")
for api in (30,35):
 def read(d):
  lines=(Path(d)/f"api-{api}"/"result.log").read_text().splitlines()
  assert any("OK (1 test)" in l for l in lines),"incomplete comparison"
  return [l.removeprefix(".").split("|") for l in lines if l.removeprefix(".").startswith("TAB|")]
 old,new=[read(d) for d in sys.argv[1:]]
 assert len(old)==len(new)>0
 changed=collections.Counter();originalMatched=0
 for o,n in zip(old,new):
  assert o[:5]+o[6:]==n[:5]+n[6:],(o,n)
  _,theme,phase,i,shown,name,sel,w,h=n; dest=full[int(i)]; suffix=", current tab" if sel=="true" else ""
  assert o[5]==dest+suffix,(phase,o)
  assert name==shown+(", "+dest if shown!=dest else "")+suffix,(phase,n)
  if o[5]!=name:changed[(shown,dest)]+=1
  else:originalMatched+=1
 print(f"API{api}: {len(new)} paired tab states; all captions, selection flags, dimensions and ordering identical. "
       f"Exact name match {originalMatched}/{len(old)} -> {len(new)}/{len(new)}. "
       f"Renamed aliases: "+", ".join(f"{a}/{b}={n}" for (a,b),n in sorted(changed.items())))
