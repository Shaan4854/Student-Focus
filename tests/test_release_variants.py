"""User-visible compatibility contracts for separately installed Android test tracks."""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
A = "{http://schemas.android.com/apk/res/android}"
BASE = "com.shaanguard.studyfocus"
PACKAGES = {"original": BASE, "themes": BASE+".themes", "lab": BASE+".lab",
            "lab-candidate": BASE+".hardened.lab", "calm-preview": BASE+".calm.preview.lab"}
EXPECTED = {"activity": {"MainActivity": ("true",None)},
            "receiver": {"FocusAdminReceiver": ("true","android.permission.BIND_DEVICE_ADMIN"),
                         "FocusWidgetProvider": ("false",None), "QuietExpiryReceiver": ("false",None)},
            "service": {"GuardService": ("true","android.permission.BIND_ACCESSIBILITY_SERVICE"),
                        "FocusTileService": ("true","android.permission.BIND_QUICK_SETTINGS_TILE")}}


def execute(*args):
    return subprocess.run([sys.executable, *map(str,args)], capture_output=True, text=True, check=True)


class ReleaseVariants(unittest.TestCase):
    def test_staging_preserves_namespaces_permissions_and_recovery(self):
        with tempfile.TemporaryDirectory() as tmp:
            for variant,identity in PACKAGES.items():
                with self.subTest(variant=variant):
                    stage=Path(tmp)/variant
                    execute(ROOT/"tools/stage-variant.py", ROOT/"app/src/main",stage,variant)
                    m=ET.parse(stage/"AndroidManifest.xml").getroot()
                    self.assertEqual(m.get("package"),identity)
                    self.assertEqual({n.get(A+"name") for n in m.findall("uses-permission")},
                        {"android.permission.PACKAGE_USAGE_STATS", "android.permission.ACCESS_NOTIFICATION_POLICY"} |
                        (set() if identity.endswith(".lab") else {"android.permission.INTERNET"}))
                    for kind,entries in EXPECTED.items():
                        actual={}
                        for e in m.find("application").findall(kind):
                            name=e.get(A+"name")
                            # Resolve relative names as Android would; the Kotlin namespace never moves.
                            name=identity+name if name.startswith(".") else name
                            self.assertTrue(name.startswith(BASE+"."))
                            actual[name[len(BASE)+1:]]=(e.get(A+"exported"),e.get(A+"permission"))
                            if name.endswith(".QuietExpiryReceiver"):
                                self.assertFalse(e.findall("intent-filter"))
                        self.assertEqual(actual,entries)
                    kt=stage/"java/com/shaanguard/studyfocus"
                    c=(kt/"Core.kt").read_text()
                    predicate=c[c.index("fun isEssential("): c.index("fun validate(")]
                    for sibling in PACKAGES.values():
                        self.assertIn(f'packageName == "{sibling}"',predicate)
                    if variant!="original":
                        self.assertIn('context.packageName + ".OPEN_FOCUS"',(kt/"Platform.kt").read_text())
                    if variant=="calm-preview":
                        self.assertIn("Apps → ${getString(R.string.app_name)} → App info", (kt/"MainActivity.kt").read_text())
                        labels=ET.parse(stage/"res/values/strings.xml")
                        self.assertEqual(labels.find(".//string[@name='app_name']").text,"Student Focus Calm Preview")
                        self.assertIn("Calm Preview",labels.find(".//string[@name='guard_name']").text)
                        self.assertIn("Calm Preview",labels.find(".//string[@name='admin_label']").text)
                        self.assertTrue(identity.endswith(".lab"))
                    if variant=="lab-candidate":
                        labels=ET.parse(stage/"res/values/strings.xml")
                        self.assertEqual(labels.find(".//string[@name='app_name']").text,"Student Focus Lab RC")
                        self.assertTrue(identity.endswith(".lab"))

    def test_missing_signing_material_is_not_recreated(self):
        # This isolated harness has neither a source tree nor signing material. The
        # default build must fail before staging or attempting to generate a new key.
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            tools=root/"tools"
            tools.mkdir()
            shutil.copyfile(ROOT/"tools/build.sh",tools/"build.sh")
            env={k:v for k,v in os.environ.items() if not k.startswith("FOCUS_KEY")}
            for variant,reason in [("lab-candidate","Existing Lab RC signer unavailable"),("calm-preview","Calm Preview signer unavailable")]:
                env.update(FOCUS_VARIANT=variant,FOCUS_TOOLCHAIN=str(root/"absent-toolchain"))
                result=subprocess.run(["bash",str(tools/"build.sh")],capture_output=True,text=True,env=env)
                with self.subTest(variant=variant):
                    self.assertNotEqual(result.returncode,0)
                    self.assertIn(reason,result.stderr)
                    self.assertFalse((root/"absent-toolchain").exists())
                    self.assertFalse(list((root/"build").rglob("*.apk")))

    def test_source_export_keeps_every_scene_and_feature_map(self):
        with tempfile.TemporaryDirectory() as tmp:
            out=Path(tmp)/"source"
            execute(ROOT/"tools/export-public-source.py",out)
            self.assertEqual((out/"FEATURE_MAP.md").read_bytes(),(ROOT/"FEATURE_MAP.md").read_bytes())
            self.assertEqual((out/"README.md").read_bytes(),(ROOT/"README.md").read_bytes())
            scenes=Path("app/src/main/assets/scenes")
            files=sorted((ROOT/scenes).glob("*.webp"))
            self.assertGreaterEqual(len(files),10)
            self.assertEqual({p.name for p in files},{p.name for p in (out/scenes).glob("*.webp")})
            for p in files:
                self.assertEqual(p.read_bytes(),(out/scenes/p.name).read_bytes())
            if (ROOT/"HARDENING.md").exists():
                self.assertEqual((out/"HARDENING.md").read_bytes(),(ROOT/"HARDENING.md").read_bytes())
            self.assertEqual((out/"tools/build.sh").stat().st_mode & 0o111,0o111)
            self.assertFalse(any(p.suffix in {".apk",".p12",".jks",".keystore",".pem",".env"} for p in out.rglob("*")))


if __name__=="__main__":
    unittest.main()
