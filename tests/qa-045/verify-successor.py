#!/usr/bin/env python3
"""Read-only exact 0.4.4 → 0.4.5 source scope check; no APK/key/device interaction."""
from pathlib import Path
from zipfile import ZipFile
import argparse, hashlib, json, re

BASELINE = "6fc3d01bc045a3209f96194d9011b1938f0921e14c696638fa38e7ab9bda8cec"
APP = "app/src/main/"
K = APP + "java/com/shaanguard/studyfocus/"
EXPECTED = {K+"FocusPages.kt", K+"GuardService.kt", K+"MainActivity.kt", K+"GuardDiagnosticProbe.kt"}
def require(cond, message):
    if not cond:
        raise RuntimeError(message)
def method(src, tag):
    at=src.index(tag); pos=src.index("{",at); n=0
    for end in range(pos,len(src)):
        if src[end]=="{": n+=1
        elif src[end]=="}":
            n-=1
            if n==0:return src[at:end+1]
    raise RuntimeError("Cannot identify "+tag)
def main():
    p=argparse.ArgumentParser()
    p.add_argument("--baseline-zip",required=True,type=Path)
    p.add_argument("--candidate",required=True,type=Path)
    p.add_argument("--out",required=True,type=Path)
    a=p.parse_args()
    require(hashlib.sha256(a.baseline_zip.read_bytes()).hexdigest()==BASELINE,"Wrong baseline archive")
    require(not a.out.exists(),"Provide a new report path")
    with ZipFile(a.baseline_zip) as z:
        require(z.testzip() is None,"Baseline ZIP CRC failed")
        old={n:z.read(n) for n in z.namelist() if not n.endswith("/")}
    root=a.candidate.resolve()
    cur={f.relative_to(root).as_posix():f.read_bytes() for f in (root/APP).rglob("*") if f.is_file() and not f.is_symlink()}
    prior={n:v for n,v in old.items() if n.startswith(APP)}
    require(not set(prior)-set(cur),"Missing prior production file")
    changed={n for n,v in cur.items() if prior.get(n)!=v}
    require(changed==EXPECTED,"Unexpected production diff: "+str(sorted(changed^EXPECTED)))
    tests=[n for n in old if n.startswith("tests/")]
    require(all((root/n).is_file() for n in tests),"Prior source/test missing")
    proof0=prior[K+"GuardService.kt"].decode()
    proof1=cur[K+"GuardService.kt"].decode()
    old_method=method(proof0,"    private fun proof(")
    new_method=method(proof1,"    private fun proof(")
    normalized=new_method.replace(", probeEntry: Boolean","").replace(
        "        fun reject(reason: GuardProbeReason): WindowProof? { GuardDiagnosticProbe.record(reason,probeEntry); return null }\n","")
    normalized=re.sub(r"return reject\(GuardProbeReason\.[A-Z_]+\)","return null",normalized)
    require(normalized==old_method,"Proof decisions changed")
    preserved=[]
    for name in ("discover","eligible","onAccessibilityEvent","listenGranular","retryWindowOnce","invalidateUsage","forget","usage","pause","dismiss"):
        m=re.search(r"^    (?:private |override )?fun "+name+r"\(",proof0,re.M)
        require(m is not None,"Missing safety method "+name)
        # invalidateUsage is a one-line braced method; this extraction preserves the exact body.
        tag=m.group(0)
        require(method(proof0,tag)==method(proof1,tag),"Unexpected safety change: "+name)
        preserved.append(name)
    probe=cur[K+"GuardDiagnosticProbe.kt"].decode()
    require(len(re.findall(r"\bvar\s",probe))==1 and "var latest: GuardProbeReason? = null" in probe,"Unexpected diagnostic state")
    require("if (capture && latest != null) latest = reason" in probe and "fun clear() { latest = null }" in probe,"Missing explicit memory gate")
    for token in ("import ","android.","SharedPreferences","SystemClock","Handler","postDelayed","packageName","println(","Log.","File(","http","List<","Map<","Array<"):
        require(token not in probe,"Forbidden probe data/API: "+token)
    report={"baseline_zip_sha256":BASELINE,"changed_production_files":sorted(changed),
            "unchanged_prior_production_files":len(prior)-len(changed&prior.keys()),
            "prior_test_files_preserved":len(tests),"identical_normalized_proof":True,
            "identical_safety_methods":preserved,"probe_one_enum_only":True,
            "manifest_resources_schema_source_unchanged":True,"scope":"source only; no OEM/runtime performance claim"}
    a.out.parent.mkdir(parents=True,exist_ok=True);a.out.write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps(report,indent=2))
if __name__=="__main__":main()
