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
    group=p.add_mutually_exclusive_group()
    group.add_argument("--lab", action="store_true",help="Existing offline Lab install track")
    group.add_argument("--lab-candidate", action="store_true",help="0.4.5 offline Lab RC update")
    group.add_argument("--calm-preview", action="store_true",help="Independent offline Calm Preview install")
    a=p.parse_args()
    def tree(path): return run(a.aapt2,["dump","xmltree",a.apk,"--file",path])
    privs=run(a.aapt2,["dump","permissions",a.apk])
    expected={"android.permission.PACKAGE_USAGE_STATS", "android.permission.ACCESS_NOTIFICATION_POLICY"}
    if not (a.lab or a.lab_candidate or a.calm_preview):expected.add("android.permission.INTERNET")
    else:
        badging=run(a.aapt2,["dump","badging",a.apk])
        pkg="com.shaanguard.studyfocus.hardened.lab" if a.lab_candidate else "com.shaanguard.studyfocus.lab"
        if a.calm_preview:pkg="com.shaanguard.studyfocus.calm.preview.lab"
        require(re.search(r"^package: name='"+re.escape(pkg)+r"'",badging,re.M),"Unexpected offline install identity")
        if a.calm_preview:
            require(re.search(r"^package: [^\n]*versionCode='2' [^\n]*versionName='0\.4\.5-calm\.2'",badging,re.M),"Wrong preview version")
            require(re.search(r"^application-label:'Student Focus Calm Preview'$",badging,re.M),"Ambiguous preview launcher label")
        if a.lab_candidate:
            require(re.search(r"^package: [^\n]*versionCode='11' [^\n]*versionName='0\.4\.5'",badging,re.M),"Wrong candidate version")
        if a.lab_candidate or a.calm_preview:
            require(re.search(r"^(?:minSdkVersion|sdkVersion):'26'$",badging,re.M) and re.search(r"^targetSdkVersion:'35'$",badging,re.M),"Unexpected SDK compatibility range")
    require(set(re.findall(r"uses-permission(?:-sdk-\d+)?: name='([^']+)'",privs))==expected,"Unexpected manifest permission set")
    man=tree("AndroidManifest.xml")
    require(re.search(r"android:allowBackup[^\n]*=(false|0x0|0)\b",man),"Backup not disabled")
    require("android:dataExtractionRules" in man and "android:fullBackupContent" in man,"Missing backup rule references")
    require(re.search(r"android:usesCleartextTraffic[^\n]*=(false|0x0|0)\b",man),"Cleartext permitted")
    expected_components={
        "MainActivity":("activity",True,None),
        "GuardService":("service",True,"android.permission.BIND_ACCESSIBILITY_SERVICE"),
        "FocusAdminReceiver":("receiver",True,"android.permission.BIND_DEVICE_ADMIN"),
        "FocusWidgetProvider":("receiver",False,None),
        "FocusTileService":("service",True,"android.permission.BIND_QUICK_SETTINGS_TILE"),
        "QuietExpiryReceiver":("receiver",False,None),
    }
    components={}
    component_lines=list(re.finditer(r"^( +)E: (activity|activity-alias|service|receiver|provider) \(line=\d+\).*$",man,re.M))
    for match in component_lines:
        indent=match.group(1)
        tail=man[match.end():]
        # Restrict fields and intent filters to this component's tree. Siblings and
        # parent elements use less-than-or-equal indentation in SDK xmltree output.
        stop=re.search(r"^ {0,"+str(len(indent))+r"}E: ",tail,re.M)
        body=tail[:stop.start()] if stop else tail
        def attribute(key):
            field=re.search(r"^"+indent+r"  A: [^\n]*android:"+key+r"\([^)]*\)=(\"[^\"]*\"|[^\n ]+)",body,re.M)
            return field.group(1).strip('"') if field else None
        name=attribute("name")
        namespace="com.shaanguard.studyfocus."
        require(name is not None and name.startswith(namespace),"Unexpected component name")
        name=name[len(namespace):]
        require(name not in components,"Duplicate packaged component")
        exposed=attribute("exported")
        require(exposed in ("true","false","0x0","0","0xffffffff","1"),"Explicit exported value missing")
        components[name]=(match.group(2),exposed in ("true","0xffffffff","1"),attribute("permission"))
        if name=="QuietExpiryReceiver":
            require("E: intent-filter " not in body,"Quiet expiry may only receive explicit private broadcasts")
    require(components==expected_components,"Unexpected packaged component exposure: "+str(components))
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
          "private quiet-expiry receiver, disclosed non-gesture accessibility service, no widget polling, 27 explicit backup/transfer exclusions.")
if __name__ == "__main__":
    try: main()
    except (OSError,RuntimeError,subprocess.CalledProcessError,ValueError) as e:
        print("FAIL:",e,file=sys.stderr);sys.exit(1)
