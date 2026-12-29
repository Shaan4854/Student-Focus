"""Host-only exercising the actual QA CLI with local fake adb/aapt2 binaries.

Never connects to an emulator or phone. Fake APK bytes and metadata are fixtures,
not claims of APK installability or Android runtime behavior.
"""
from pathlib import Path
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
PKG = "com.shaanguard.studyfocus.hardened.lab"


class SmokePreflight(unittest.TestCase):
    def setUp(self):
        holder=tempfile.TemporaryDirectory()
        self.addCleanup(holder.cleanup)
        self.tmp=Path(holder.name)
        self.root=self.tmp/"suite"
        (self.root/"tests").mkdir(parents=True)
        (self.root/"build/qa").mkdir(parents=True)
        for name in ("device-smoke.py","smoke_preflight.py"):
            shutil.copyfile(ROOT/"tests"/name,self.root/"tests"/name)
        self.script=self.root/"tests/device-smoke.py"
        self.app=self.tmp/"candidate.apk"
        self.app.write_bytes(b"synthetic intended APK bytes")
        self.sha=hashlib.sha256(self.app.read_bytes()).hexdigest()
        for name in ("test-fixture.apk","test-probe.apk"):
            (self.root/"build/qa"/name).write_bytes(name.encode())
        self.log=self.tmp/"adb.jsonl"
        self.marker=self.tmp/"installation"
        self.out=self.tmp/"results"
        self.bin=self.tmp/"bin"; self.bin.mkdir()
        self.env={k:v for k,v in os.environ.items() if not k.startswith("FOCUS_QA_")}
        self.env.update(PATH=str(self.bin)+os.pathsep+os.environ.get("PATH",""),
            FAKE_LOG=str(self.log), FAKE_APP=str(self.app),
            FAKE_FIXTURES=str(self.root/"build/qa"), FAKE_INSTALL=str(self.marker),
            FAKE_INSTALL_MODE="correct", FAKE_BOOT="1",
            FAKE_QEMU="1", FAKE_BUILD="userdebug",
            FAKE_PACKAGE=PKG, FAKE_VERSION="0.4.3", FAKE_CODE="9")
        self.exe("aapt2",'''import os
print("package: name='%s' versionCode='%s' versionName='%s'" %
      (os.environ["FAKE_PACKAGE"],os.environ["FAKE_CODE"],os.environ["FAKE_VERSION"]))
''')
        self.exe("adb",'''import sys,os,json,shlex
from pathlib import Path
argv=sys.argv[1:]
assert argv[:2]==["-s","emulator-5554"],argv
cmd=argv[2:]
with Path(os.environ["FAKE_LOG"]).open("a") as f:f.write(json.dumps(cmd)+"\\n")
mode=os.environ["FAKE_INSTALL_MODE"]
marker=Path(os.environ["FAKE_INSTALL"])
if cmd and cmd[0]=="shell":
    s=shlex.split(cmd[1])
    if s[0]=="getprop":
        values={"sys.boot_completed":os.environ["FAKE_BOOT"], "ro.kernel.qemu":os.environ["FAKE_QEMU"],
                "ro.boot.qemu":"0","ro.build.type":os.environ["FAKE_BUILD"],
                "ro.build.version.sdk":"30","ro.build.fingerprint":"fake-host-test"}
        print(values[s[1]])
    elif s[:2]==["pm","path"]:
        pkg=s[2]
        if pkg=="com.shaanguard.studyfocus.hardened.lab":
            if mode=="absent" and not marker.exists():sys.exit(1)
            print("package:/synthetic/candidate.apk")
        elif pkg=="org.focusqa.fixture":print("package:/synthetic/test-fixture.apk")
        elif pkg=="org.focusqa.probe":print("package:/synthetic/test-probe.apk")
        else:sys.exit(1)
    elif s[:2]==["pm","clear"]:print("Success")
    elif s[0] in {"input","wm","settings","dumpsys","logcat"}:print("")
    else:raise RuntimeError(s)
elif cmd[:2]==["exec-out","cat"]:
    name=Path(cmd[2]).name
    if name=="candidate.apk":
        data=b"wrong APK" if mode=="wrong" else Path(os.environ["FAKE_APP"]).read_bytes()
    else:data=(Path(os.environ["FAKE_FIXTURES"])/name).read_bytes()
    sys.stdout.buffer.write(data)
elif cmd[0]=="install":
    marker.write_text("installed");print("Success")
elif cmd[0]=="uninstall":print("Success")
else:raise RuntimeError(cmd)
''')

    def exe(self,name,body):
        p=self.bin/name
        p.write_text("#!"+sys.executable+"\n"+body)
        p.chmod(0o755)

    def run_cli(self,phase="setup",erase=True,serial="emulator-5554",include_apk=True,
                digest=None,version="0.4.3",code=9,explicit=True,env_changes=None,optimized=False):
        env=self.env.copy(); env.update(env_changes or {})
        flags=["--serial",serial,"--phase",phase,"--out",str(self.out),
               "--aapt2",str(self.bin/"aapt2")]
        if explicit:
            flags.extend(["--apk-sha256",self.sha if digest is None else digest,
                          "--version-name",version,"--version-code",str(code)])
            if include_apk: flags.extend(["--apk",str(self.app)])
        if erase:flags.append("--erase-test-data")
        flags.append("--fresh-disposable")
        return subprocess.run([sys.executable,*(["-O"] if optimized else []),str(self.script),*flags],env=env,
            capture_output=True,text=True,timeout=15)

    def commands(self):
        if not self.log.exists(): return []
        return [json.loads(s) for s in self.log.read_text().splitlines()]

    def mutation(self,include_install=True):
        # All shell commands other than reads of props/path/digest are unsafe before gating.
        return [c for c in self.commands() if c[0]=="uninstall" or (include_install and c[0]=="install")
                or c[0]=="shell" and not c[1].startswith(("pm path ","getprop "))]

    def assert_failure(self,result,message):
        self.assertNotEqual(result.returncode,0)
        self.assertIn(message,result.stderr+result.stdout)

    def test_optimized_python_cannot_disable_scenario_assertions(self):
        r=self.run_cli(optimized=True)
        self.assert_failure(r,"scenario assertions must stay enabled")
        self.assertEqual(self.commands(),[])

    def test_no_legacy_apk_default(self):
        r=self.run_cli(include_apk=False)
        self.assert_failure(r,"no previous-version fallback")
        self.assertEqual(self.commands(),[])

    def test_hash_and_version_are_independently_required(self):
        r=self.run_cli(digest="0"*64)
        self.assert_failure(r,"SHA-256 does not match")
        self.assertEqual(self.commands(),[])
        r=self.run_cli(version="0.4.2")
        self.assert_failure(r,"identity/version differs")
        self.assertEqual(self.commands(),[])
        r=self.run_cli(code=8)
        self.assert_failure(r,"identity/version differs")
        self.assertEqual(self.commands(),[])
        r=self.run_cli(env_changes={"FAKE_PACKAGE":"other.package"})
        self.assert_failure(r,"identity/version differs")
        self.assertEqual(self.commands(),[])

    def test_test_only_flags_required_before_destructive_action(self):
        for phase in ("setup","collect"):
            r=self.run_cli(phase=phase,erase=False)
            self.assert_failure(r,"--erase-test-data is required")
            self.assertEqual(self.commands(),[])

    def test_non_emulator_serial_and_non_test_package_fail_without_adb(self):
        r=self.run_cli(serial="device-phone")
        self.assert_failure(r,"synthetic emulator serial")
        self.assertEqual(self.commands(),[])
        r=self.run_cli(env_changes={"FOCUS_QA_PACKAGE":"com.example.personal"})
        self.assert_failure(r,"Unsupported Student Focus test package")
        self.assertEqual(self.commands(),[])

    def test_actual_qemu_and_debug_build_checks_precede_mutations(self):
        r=self.run_cli(env_changes={"FAKE_QEMU":"0"})
        self.assert_failure(r,"did not confirm a QEMU emulator")
        self.assertEqual(self.mutation(),[])
        r=self.run_cli(env_changes={"FAKE_BUILD":"user"})
        self.assert_failure(r,"disposable AOSP debug/engineering emulator")
        self.assertEqual(self.mutation(),[])

    def test_other_phase_refuses_wrong_installed_build(self):
        r=self.run_cli(phase="timer",erase=False,env_changes={"FAKE_INSTALL_MODE":"wrong"})
        self.assert_failure(r,"Installed APK is absent/different")
        self.assertEqual(self.mutation(),[])
        self.assertFalse(self.out.exists())

    def test_install_success_without_expected_bytes_cannot_clear(self):
        r=self.run_cli(env_changes={"FAKE_INSTALL_MODE":"wrong"})
        self.assert_failure(r,"Installed APK is absent/different")
        self.assertTrue(any(c[0]=="install" for c in self.commands()))
        self.assertFalse(any(c[0]=="shell" and c[1].startswith("pm clear ") for c in self.commands()))
        self.assertFalse((self.out/"device.json").exists())

    def test_verified_fresh_setup_and_explicit_scope(self):
        r=self.run_cli(env_changes={"FAKE_INSTALL_MODE":"absent"})
        self.assertEqual(r.returncode,0,r.stderr+r.stdout)
        cmd=self.commands()
        ix=next(i for i,c in enumerate(cmd) if c==["shell","pm clear "+PKG])
        self.assertEqual(sum(c==["shell","pm clear "+PKG] for c in cmd),1)
        self.assertTrue(any(c[0]=="install" for c in cmd[:ix]))
        self.assertIn(["exec-out","cat","/synthetic/candidate.apk"],cmd[:ix])
        data=json.loads((self.out/"device.json").read_text())
        self.assertEqual(data["apk_sha256"],self.sha)
        self.assertEqual(data["installed_apk_sha256"],self.sha)
        self.assertEqual(data["package"],PKG)
        self.assertEqual((data["version_name"],data["version_code"]),("0.4.3",9))
        self.assertTrue(data["data_cleared_by_setup"])
        self.assertFalse(data["migration_test"])
        result=json.loads((self.out/"results.jsonl").read_text())
        self.assertEqual(result["qa_scope"],"disposable-emulator-smoke-not-migration")
        self.assertFalse(result["migration_test"])
        # Repeated setup cannot append to an old output directory.
        before=len(self.commands())
        r=self.run_cli()
        self.assert_failure(r,"new empty evidence directory")
        self.assertFalse(any(c[0]=="install" or c[0]=="shell" and c[1].startswith("pm clear ") for c in self.commands()[before:]))

    def test_append_rejects_unrelated_output_context(self):
        self.out.mkdir()
        (self.out/"results.jsonl").write_text('{"scenario":"old run"}\n')
        r=self.run_cli(phase="timer",erase=False)
        self.assert_failure(r,"another or unverified smoke run")
        self.assertEqual(self.mutation(),[])

    def test_environment_only_candidate_selection_and_explicit_collect(self):
        r=self.run_cli(phase="collect",explicit=False,env_changes={
            "FOCUS_QA_APK":str(self.app),"FOCUS_QA_APK_SHA256":self.sha,
            "FOCUS_QA_VERSION_NAME":"0.4.3","FOCUS_QA_VERSION_CODE":"9"})
        self.assertEqual(r.returncode,0,r.stderr+r.stdout)
        self.assertIn(["uninstall",PKG],self.commands())
        result=json.loads((self.out/"results.jsonl").read_text())
        self.assertFalse(result["migration_test"])
        self.assertEqual(result["apk_sha256"],self.sha)


if __name__=="__main__":
    unittest.main(verbosity=2)
