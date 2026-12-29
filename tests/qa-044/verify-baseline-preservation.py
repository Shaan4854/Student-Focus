#!/usr/bin/env python3
"""Source-only preservation gate for the exact 0.4.3 export; never mutates the input trees."""
import argparse, hashlib, json, re, sys, zipfile
from pathlib import Path
import xml.etree.ElementTree as ET

BASELINE_SHA = "2d90c521b3e49c21c54f9fe493acb0fb901cb97b28dc24692a10b1355ffa0cff"
P = "app/src/main/"
K = P + "java/com/shaanguard/studyfocus/"
AND = "{http://schemas.android.com/apk/res/android}"
CORE_POLICY = ("Core.kt", "GranularClassifier.kt", "GuardUsageState.kt", "GuardService.kt",
               "StrictFocus.kt", "FocusTimerIntent.kt", "NotificationFocus.kt",
               "FocusAudioPolicy.kt", "FocusAudio.kt", "FocusStore.kt", "SessionStore.kt",
               "Platform.kt", "UpdateChecker.kt")
POLICY_XML = ("res/xml/device_admin.xml", "res/xml/guard_service.xml",
              "res/xml/backup_rules.xml", "res/xml/data_extraction_rules.xml")
SIGNIFICANT_APP_ATTRIBUTES = ("allowBackup", "fullBackupContent", "dataExtractionRules",
                              "usesCleartextTraffic", "debuggable", "testOnly",
                              "networkSecurityConfig")
SOURCE_FILES = ("FocusStore.kt", "SessionStore.kt")
SCHEMA_SQL = re.compile(r'"""(.*?)"""|"([^"\n]*(?:\\.[^"\n]*)*)"', re.S)
DB_DECL = re.compile(r'SQLiteOpenHelper\s*\([^,]+,\s*"([^"]+)"\s*,\s*null\s*,\s*(\d+)')
PREFS = re.compile(r'\.(?:getBoolean|getLong|getInt|getString|getFloat|putBoolean|putLong|putInt|putString|putFloat|remove|contains)\(\s*"([^"]+)"')
def sha(data):
    return hashlib.sha256(data).hexdigest()
def norm(s):
    return " ".join(s.split())
def read_zip(path):
    if sha(path.read_bytes()) != BASELINE_SHA:
        raise RuntimeError("Baseline ZIP mismatch: require exact 0.4.3 Source-QA artifact.")
    with zipfile.ZipFile(path) as z:
        names=z.namelist()
        if len(names)!=len(set(names)):
            raise RuntimeError("Ambiguous duplicate ZIP names.")
        return {n:z.read(n) for n in names if not n.endswith("/")}
def read_dir(path):
    needed = ("app/src/main/AndroidManifest.xml", "app/src/main/java/com/shaanguard/studyfocus/SessionStore.kt")
    if not all((path/name).is_file() for name in needed):
        raise RuntimeError("Pass archived-source-style candidate root, not wrong parent or APK.")
    output={}
    for sub in ("app","tests","tools"):
        for file in (path/sub).rglob("*"):
            if file.is_file() and not file.is_symlink() and "__pycache__" not in file.parts and file.suffix!=".pyc":
                output[file.relative_to(path).as_posix()]=file.read_bytes()
    return output
def canonical(node):
    # Order of equivalent intent-filter/permission items is not security-relevant.
    return (node.tag, sorted(node.attrib.items()), (node.text or "").strip(),
            sorted([canonical(c) for c in node], key=lambda x: json.dumps(x,sort_keys=True)))
def manifest(data):
    root=ET.fromstring(data)
    app=root.find("application")
    if app is None: raise RuntimeError("Missing manifest application.")
    return {
        "source_package":root.get("package"),
        "top_security_declarations":sorted([canonical(n) for n in root if n.tag!="application"],key=lambda x:json.dumps(x)),
        "app_security_attrs":{k:app.get(AND+k) for k in SIGNIFICANT_APP_ATTRIBUTES},
        "components_and_metadata":sorted([canonical(n) for n in app],key=lambda x:json.dumps(x)),
        "appearance_attrs": {k:app.get(AND+k) for k in ("icon","theme","label","supportsRtl")},
    }
def schemas(text):
    strings=[m[1] if m[1] is not None else m[2] for m in SCHEMA_SQL.finditer(text)]
    return {"db_helpers":DB_DECL.findall(text),
            "ddl":sorted(norm(s) for s in strings if re.match(r"\s*(CREATE|ALTER|DROP)\s+(TABLE|INDEX|TRIGGER|VIEW)\b",s,re.I))}
def analyze(baseline,candidate):
    hard=[];review=[];passed=[]
    def block(name,detail):hard.append({"test":name,"detail":detail})
    def flag(name,detail):review.append({"test":name,"detail":detail})
    def same(path):
        return path in baseline and path in candidate and baseline[path]==candidate[path]
    bm=manifest(baseline[P+"AndroidManifest.xml"])
    cm=manifest(candidate[P+"AndroidManifest.xml"])
    for field in ("source_package","top_security_declarations","app_security_attrs","components_and_metadata"):
        if bm[field]!=cm[field]:
            block("source_manifest_"+field,{"baseline":bm[field],"candidate":cm[field],"reason":"Unreviewed security/component change"})
        else:passed.append("source_manifest_"+field)
    if bm["appearance_attrs"]!=cm["appearance_attrs"]:
        flag("manifest_appearance",{"baseline":bm["appearance_attrs"],"candidate":cm["appearance_attrs"]})
    for r in POLICY_XML:
        p=P+r
        if not same(p):block("safety_policy_xml",p)
        else:passed.append(p)
    # The plan explicitly preserves original artwork/music/asset licensing.
    originals=sorted(n for n in baseline if n.startswith(P+"assets/") or n.startswith(P+"res/raw/"))
    for n in originals:
        if not same(n):block("original_asset",n)
    if all(same(n) for n in originals):passed.append(f"{len(originals)} original artwork/audio/license assets unchanged")
    for fname in SOURCE_FILES:
        n=K+fname
        if n not in candidate: block("storage_source_missing",n);continue
        old,new=schemas(baseline[n].decode()),schemas(candidate[n].decode())
        if old!=new:
            block("db_schema_or_identity_requires_explicit_migration",{"file":fname,"baseline":old,"candidate":new})
        else:passed.append(f"{fname} DB identity/version/DDL unchanged")
    for fname in CORE_POLICY:
        n=K+fname
        if n not in candidate:block("protected_behavior_source_missing",n)
        elif not same(n):flag("protected_behavior_requires_independent_review",{"file":fname,"baseline_sha256":sha(baseline[n]),"candidate_sha256":sha(candidate[n])})
        else:passed.append(f"{fname} byte-identical")
    old_keys=set();new_keys=set()
    for tree,keys in ((baseline,old_keys),(candidate,new_keys)):
        for n,d in tree.items():
            if n.startswith(K) and n.endswith(".kt"):keys.update(PREFS.findall(d.decode()))
    if old_keys-new_keys:
        flag("literal_preference_keys_disappeared",sorted(old_keys-new_keys))
    missing=sorted(n for n in baseline if n.startswith("tests/") and n not in candidate)
    if missing:block("existing_tests_removed_requires_explanation",missing)
    changes=sorted(n for n in baseline if n.startswith("tests/") and n in candidate and not same(n))
    if changes:flag("existing_test_changes_require_review_not_weakened",changes)
    if not missing:passed.append("No archived baseline test file removed")
    # Keep original native feature files unless an explicit reviewed refactor maps them.
    missing_app=sorted(n for n in baseline if n.startswith(P) and n not in candidate)
    if missing_app:block("existing_app_file_removed_requires_feature_preservation_review",missing_app)
    changed=sorted(n for n in baseline if n.startswith(("app/","tools/")) and n in candidate and not same(n))
    added=sorted(n for n in candidate if n.startswith(("app/","tests/","tools/")) and n not in baseline)
    return {"baseline_zip_sha256":BASELINE_SHA,"source_only":True,"passed_checks":passed,
            "hard_blockers":hard,"needs_independent_review":review,"changed_app_or_tools":changed,
            "added_app_or_test_or_tools":added,"literal_preference_keys_added":sorted(new_keys-old_keys),
            "disposition":"BLOCKER" if hard else "REVIEW" if review else "UNCHANGED_CONTRACTS",
            "limitations":["Source-only comparison; staged Lab manifest/APK/signer must be separately verified.",
              "Raw Kotlin fingerprints flag changes, not prove safe behavior. Approved narrow behavior edits require tests.",
              "Literal SQL/key extraction is not a Kotlin AST parse; compare schema and migration tests independently.",
              "No completeness, runtime, battery, 200% font or retail compatibility claim."]}
def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--baseline-zip",type=Path,required=True)
    ap.add_argument("--candidate",type=Path,required=True)
    ap.add_argument("--out",type=Path,required=True,help="New report path outside either source tree")
    a=ap.parse_args()
    cand=a.candidate.resolve();out=a.out.resolve()
    if out.is_relative_to(cand):
        raise RuntimeError("Report path must be outside candidate source tree.")
    if out.exists():
        raise RuntimeError("Use a new report path; preserve previous evidence.")
    r=analyze(read_zip(a.baseline_zip),read_dir(cand))
    out.parent.mkdir(parents=True,exist_ok=True);out.write_text(json.dumps(r,indent=2)+"\n")
    print(json.dumps({k:r[k] for k in ("disposition","hard_blockers","needs_independent_review")},indent=2))
    return 2 if r["hard_blockers"] else 0
if __name__=="__main__":sys.exit(main())
