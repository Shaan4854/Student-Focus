#!/usr/bin/env python3
from pathlib import Path
import sys
if len(sys.argv)!=3:sys.exit("usage: compare-visual.py <old visual-run> <new visual-run>")
for api in (30,35):
 def data(d):
  lines=[l.removeprefix(".") for l in (Path(d)/f"api-{api}"/"result.log").read_text().splitlines()]
  assert "OK (1 test)" in lines
  return [l for l in lines if l.startswith(("PIX|","SWEEP|"))]
 a,b=map(data,sys.argv[1:]);assert a==b and len(a)==13, (api, list(zip(a,b)))
 assert len({l.split('|')[1] for l in a if l.startswith('PIX|')})==12
 print(f"API{api}: all 12 baseline and candidate 320dp/200% selected-Insights navigation bar native-pixel SHA-256s match, plus same 91 measured-width variants.")
 print(next(l for l in a if l.startswith("SWEEP|")))
 for l in a:
  if l.startswith("PIX|"):print(l)
