"""Check platform declarations in an actual packaged APK. Pass the SDK aapt2 path and APK.
  python3 tests/verify_packaged_platform.py /path/to/aapt2 Student-Focus.apk
Use apksigner separately to verify the signing certificate and signature.
"""
import argparse
import pathlib
import re
import subprocess
import sys

def run(exe, args):
    return subprocess.check_output([str(exe),*map(str,args)],text=True,stderr=subprocess.STDOUT)

def require(ok, text):
    if not ok: raise RuntimeError(text)

def main():
    p=argparse.ArgumentParser()
    p.add_argument("aapt2",type=pathlib.Path)
    p.add_argument("apk",type=pathlib.Path)
    p.add_argument("--lab", action="store_true")
    a=p.parse_args()
    def tree(path): return run(a.aapt2,["dump","xmltree",a.apk,"--file",path])
    privs=run(a.aapt2,["dump","permissions",a.apk])
    expected={"android.permission.PACKAGE_USAGE_STATS"}
    if not a.lab:expected.add("android.permission.INTERNET")
    else:require("com.shaanguard.studyfocus.lab" in privs,"Unexpected lab identity")
    require(set(re.findall(r"uses-permission(?:-sdk-\d+)?: name='([^']+)'",privs))==expected,"Unexpected manifest permission set")
    man=tree("AndroidManifest.xml")
    require(re.search(r"android:allowBackup[^\n]*=(false|0x0|0)\b",man),"Backup not disabled")
    require("android:dataExtractionRules" in man and "android:fullBackupContent" in man,"Missing backup rule references")
    for s in ["android.permission.BIND_ACCESSIBILITY_SERVICE", "android.permission.BIND_DEVICE_ADMIN", "android.permission.BIND_QUICK_SETTINGS_TILE"]:
        require(s in man,"Missing component system binding "+s)
    require("android.permission.QUERY_ALL_PACKAGES" not in man and "android.permission.REQUEST_INSTALL_PACKAGES" not in man,"Unwanted all-package access or installation permission")
    domains={"root","file","database","sharedpref","external","device_root","device_file","device_database","device_sharedpref"}
    def excludes(t):
        nodes=re.split(r"E: exclude \(line=\d+\)",t)[1:]
        found=set()
        for node in nodes:
            d=re.search(r'A: domain="([^"]+)"',node)
            require(d is not None and 'A: path="."' in node,'Incomplete exclusion')
            found.add(d.group(1))
        require(len(nodes)==len(domains) and found==domains and "E: include " not in t,"Missing or duplicate backup exclusion")
    excludes(tree("res/xml/backup_rules.xml"))
    cloud,transfer=tree("res/xml/data_extraction_rules.xml").split("E: device-transfer ",1)
    require("E: cloud-backup " in cloud,"No cloud backup rule section")
    excludes(cloud); excludes(transfer)
    admin=tree("res/xml/device_admin.xml")
    require(re.findall(r'E: ([a-z-]+) \(',admin)==["device-admin","uses-policies"],"Device admin is not zero-policy")
    guard=tree("res/xml/guard_service.xml")
    require("canRetrieveWindowContent" in guard,"Missing disclosed content access")
    require("canPerformGestures" not in guard and "canTakeScreenshot" not in guard,"Unexpected accessibility specialty")
    wid=tree("res/xml/widget_info.xml")
    require(re.search(r'android:updatePeriodMillis[^\n]*=(?:0x0|0)\b',wid),"Polling widget")
    print("PASS: packaged permission allowlist, protected components, variant-specific network policy, zero admin policies, "+
          "disclosed non-gesture accessibility service, no widget polling, 27 explicit backup/transfer exclusions.")
if __name__ == "__main__":
    try: main()
    except (OSError,RuntimeError,subprocess.CalledProcessError,ValueError) as e:
        print("FAIL:",e,file=sys.stderr);sys.exit(1)
