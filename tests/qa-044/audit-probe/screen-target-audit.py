#!/usr/bin/env python3
"""Flags potential undersized visible native interactive bounds; MANUAL inspection still required."""
import json,sys
from pathlib import Path

def candidates(report):
    density=report.get("density",0)
    if not isinstance(density,(int,float)) or density<=0:raise ValueError("Need actual fixture density")
    bounds=[]
    nodes={n["path"]:n for n in report["nodes"]}
    for n in nodes.values():
        if not(n.get("visible") and n.get("enabled") and (n.get("clickable") or n.get("long_clickable") or n.get("editable"))):continue
        w=(n["right"]-n["left"])/density;h=(n["bottom"]-n["top"])/density
        if w>=48 and h>=48:continue
        # Scroll clipping or parent TouchDelegate can enlarge actual target.
        # Flag, never automatically call inaccessible or pass.
        parent="/".join(n["path"].split("/")[:-1])
        ancestor=nodes.get(parent)
        larger_parent=bool(ancestor and ancestor.get("clickable") and
                          (ancestor["right"]-ancestor["left"])/density>=48 and
                          (ancestor["bottom"]-ancestor["top"])/density>=48)
        label=n.get("text") or n.get("desc") or "(unlabeled)"
        bounds.append({"path":n["path"],"label":label,"width_dp":round(w,2),"height_dp":round(h,2),
                       "larger_clickable_parent":larger_parent,"status":"MANUAL_VERIFY_ACTUAL_HIT_REGION_OR_SCROLL"})
    return bounds
if __name__=="__main__":
    path=Path(sys.argv[1]);allreports=[]
    for snap in sorted(path.glob("*.json")):
        data=json.loads(snap.read_text())
        if "nodes" not in data:continue
        allreports.append({"capture":snap.stem,"interactive_bounds_candidates":candidates(data),
                            "note":"Native tree candidate flags only, manually inspect actual TouchDelegate/scroll, contrast, screen-reader/keyboard and clipped text."})
    print(json.dumps(allreports,indent=2))
