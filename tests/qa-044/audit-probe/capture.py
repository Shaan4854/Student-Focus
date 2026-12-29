#!/usr/bin/env python3
"""Exact-APK, disposable-only, no erase/downgrade helper for native layout QA."""
import argparse, hashlib, json, os, re, shlex, subprocess, sys, time
from pathlib import Path
HERE=Path(__file__).resolve().parent
# Copy of exact 0.4.3 frozen test preflight; never trust modified candidate gate.
sys.path.insert(0,str(HERE))
from baseline_smoke_preflight import validate_intent, verify_apk, verify_disposable_device, verify_installed, require
TARGET="com.shaanguard.studyfocus.hardened.lab"
ACT=TARGET+"/com.shaanguard.studyfocus.MainActivity"
PROBE="org.focusqa.auditprobe"
TAG=re.compile(r"[A-Za-z0-9._-]{1,80}")
DENY_TAPS=re.compile(r"(^|\s)(delete|erase|uninstall|reset|clear)(\s|$)",re.I)

def parse_plan(text,allow):
    steps=text.strip().split(";")
    require(1<=len(steps)<=120 and len(text)<=4000,"Provide bounded explicit plan.")
    tags=[]
    for step in steps:
        op,col,val=step.partition(":")
        require(op in {"tap","tapFind","type","burst","expect","expectFind","scrollForward","scrollBackward","capture"},"Unknown fixture action")
        if op in {"tap","tapFind","type","burst","expect","expectFind","capture"}:
            require(col and val and "\n" not in val and "\r" not in val,"Missing or invalid native label/tag")
        else:require(not col,"Scroll operations take no arguments")
        if op in {"tap","tapFind","type","burst"}:
            require(allow,"Native taps require explicit --allow-ui-actions on the disposable fixture")
            if op in {"tap","tapFind","burst"}:require(not DENY_TAPS.search(val),"Destructive taps prohibited in this non-destructive capture harness")
            else:
                label,equals,content=val.partition("=")
                require(label and equals and re.fullmatch(r"[A-Za-z0-9 ._-]{1,72}",content),
                        "Only bounded synthetic text for actual editable fixture controls")
        if op=="capture":
            require(TAG.fullmatch(val) is not None and val not in tags,"Distinct safe capture tags only")
            tags.append(val)
    require(tags,"Include at least one actual screen capture")
    return tags

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--serial",required=True)
    p.add_argument("--fresh-disposable",action="store_true",required=True)
    p.add_argument("--apk",type=Path,required=True)
    p.add_argument("--apk-sha256",required=True)
    p.add_argument("--version-name",required=True)
    p.add_argument("--version-code",type=int,required=True)
    p.add_argument("--aapt2",required=True)
    p.add_argument("--probe-apk",type=Path,required=True,help="Locally built separate fixture")
    p.add_argument("--install-probe",action="store_true",help="Only install the test-only fixture if missing/different")
    p.add_argument("--plan-file",type=Path,required=True)
    p.add_argument("--allow-ui-actions",action="store_true",help="Permit non-destructive native taps in synthetic app")
    p.add_argument("--launch",choices=["today","rules","focus","plan","insights","settings"],help="Explicit standard app entry to a starting tab")
    p.add_argument("--font-scale",choices=["1.0","2.0"],help="Temporary synthetic font setting; restored in finally")
    p.add_argument("--animation-scale",choices=["0","1"],help="Temporary ALL three system animation scales; restored in finally")
    p.add_argument("--allow-display-change",action="store_true")
    p.add_argument("--out",type=Path,required=True)
    a=p.parse_args()
    validate_intent(a.serial,a.fresh_disposable,False,"layout-readonly",TARGET)
    require(__debug__,"Do not disable assertions")
    plan=a.plan_file.read_text().strip()
    tags=parse_plan(plan,a.allow_ui_actions)
    require(not(a.font_scale or a.animation_scale) or a.allow_display_change,"Explicit --allow-display-change required")
    require(not a.out.exists() or not any(a.out.iterdir()),"Use new evidence folder; never overwrite/mix captures")
    def badging(path):
        return subprocess.check_output([a.aapt2,"dump","badging",str(path)],text=True,timeout=30)
    ident=verify_apk(a.apk,a.apk_sha256,TARGET,a.version_name,a.version_code,badging)
    probe_hash=hashlib.sha256(a.probe_apk.read_bytes()).hexdigest()
    require("name='"+PROBE+"'" in badging(a.probe_apk),"Wrong test fixture")
    calls=[]
    def adb(*parts,limit=90,binary=False):
        cmd=["adb","-s",a.serial,*map(str,parts)];calls.append(shlex.join(cmd))
        got=subprocess.run(cmd,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=limit)
        require(got.returncode==0,"ADB failed: "+got.stderr.decode(errors="replace")[:300])
        return got.stdout if binary else got.stdout.decode(errors="replace").strip()
    def shell(*x,limit=90):return adb("shell",shlex.join(list(map(str,x))),limit=limit)
    def digest(package,allow_absent=False):
        cmd=["adb","-s",a.serial,"shell",shlex.join(["pm","path",package])]
        r=subprocess.run(cmd,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=30)
        calls.append(shlex.join(cmd))
        if r.returncode==1 and not r.stdout.strip() and allow_absent:return None
        require(r.returncode==0,"Package lookup failure")
        paths=r.stdout.decode().strip().splitlines()
        require(len(paths)==1 and paths[0].startswith("package:"),"Require standalone installed APK")
        return shell("sha256sum",paths[0][8:]).split()[0]
    verify_disposable_device(lambda k:shell("getprop",k))
    verify_installed(ident,digest(TARGET))
    # App-only audit fixture refuses foreign UI and is non-destructive. Still insist no
    # previously enabled guard or admin in this layout run; separate consented guard tests.
    require(shell("settings","get","secure","enabled_accessibility_services") in ("","null"),"Revoke guard on disposable emulator before layout sweep")
    active=shell("dumpsys","device_policy")
    require(TARGET+"/com.shaanguard.studyfocus.FocusAdminReceiver" not in active and TARGET+"/.FocusAdminReceiver" not in active,"Remove test admin before layout sweep")
    a.out.mkdir(exist_ok=True,parents=True)
    actual_probe=digest(PROBE,True)
    if actual_probe!=probe_hash:
        require(a.install_probe,"Install exact independent fixture first, or --install-probe")
        require("Success" in adb("install","-t",str(a.probe_apk),limit=180),"Fixture install did not succeed")
    require(digest(PROBE)==probe_hash,"Installed fixture differs from independently built test APK")
    saved={}
    def change(scope,key,value):
        if value is None:return
        saved[(scope,key)]=shell("settings","get",scope,key)
        shell("settings","put",scope,key,value)
        # Normalize float textual representations (e.g. 1 vs 1.0).
        got=shell("settings","get",scope,key)
        require(float(got)==float(value),"Setting not restored/applied as requested: "+key)
    def restore():
        issues=[]
        for (scope,key),orig in saved.items():
            try:
                if orig=="null":shell("settings","delete",scope,key)
                else:shell("settings","put",scope,key,orig)
                current=shell("settings","get",scope,key)
                require(current==orig or (current!="null" and orig!="null" and float(current)==float(orig)),"Restoration mismatch")
            except Exception as e:issues.append(f"{scope}/{key}: {e}")
        return issues
    status={"candidate_sha256":ident.apk_sha256,"version":ident.version_name,
      "code":ident.version_code,"package":TARGET,"serial":a.serial,"probe_sha256":probe_hash,
      "api":shell("getprop","ro.build.version.sdk"),"fingerprint":shell("getprop","ro.build.fingerprint"),
      "scope":"sterile-disposable-native-visual-audit-not-user-phone",
      "outcome":"INCONCLUSIVE","limitations":["fixture configuration is not direct proof app has no font override; inspect actual screenshot",
      "API30 large text does not certify API34+ nonlinear 200%", "native tree bounds are candidate touch checks, not touch delegation proof",
      "capture is not accessibility screen-reader, every-pixel clipping, frame-rate, battery or interaction-delay certification"]}
    try:
        change("system","font_scale",a.font_scale)
        for k in ("animator_duration_scale","window_animation_scale","transition_animation_scale"):
            change("global",k,a.animation_scale)
        status["settings_during"]={f"{s}/{k}":shell("settings","get",s,k) for s,k in
           (("system","font_scale"),("global","animator_duration_scale"),("global","window_animation_scale"),("global","transition_animation_scale"),("global","low_power"),("global","airplane_mode_on"))}
        status["window_size"]=shell("wm","size");status["window_density"]=shell("wm","density")
        if a.launch:
            shell("am","start","-f","0x14000000","-n",ACT,"--es","tab",a.launch)
        # Actual fixture checks active target for every operation; no arbitrary shell commands in plan.
        instrumentation=shell("am","instrument","-w","-e","plan",plan,PROBE+"/.AuditProbe",limit=900)
        (a.out/"instrumentation.txt").write_text(instrumentation)
        got=[]
        for tag in tags:
            if ("CAPTURED "+tag+" ") not in instrumentation:continue
            for ext in ("json","png"):
                # Only test fixture's debug-owned evidence files, never target app private storage.
                f=adb("exec-out","run-as",PROBE,"cat","files/"+tag+"."+ext,binary=True)
                require(f,"Empty native fixture evidence")
                (a.out/(tag+"."+ext)).write_bytes(f)
            snap=json.loads((a.out/(tag+".json")).read_text())
            require(snap["tag"]==tag and snap["target"]==TARGET and snap["nodes"],"Incorrect candidate tree evidence")
            require((a.out/(tag+".png")).read_bytes().startswith(b"\x89PNG\r\n\x1a\n"),"Expected actual PNG capture")
            got.append(tag)
        status["captured_tags"]=got
        require("AUDIT_PASS" in instrumentation and got==tags,"Fixture plan incomplete/nonpass; inspect evidence")
        verify_installed(ident,digest(TARGET))
        status["outcome"]="PASS_CAPTURE_PLAN_ONLY"
    except Exception as e:
        status["detail"]=str(e)
    finally:
        status["restoration_issues"]=restore()
        if status["restoration_issues"]:
            status["outcome"]="FAIL_RESTORATION"
        (a.out/"audit-context.json").write_text(json.dumps(status,indent=2)+"\n")
        (a.out/"commands.txt").write_text("\n".join(calls)+"\n")
        print(json.dumps(status,indent=2))
    return 0 if status["outcome"]=="PASS_CAPTURE_PLAN_ONLY" else 2

if __name__=="__main__":sys.exit(main())
