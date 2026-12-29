"""Host-only adversarial checks of independent source gate; no Android/device interaction."""
import importlib.util, unittest, os
from pathlib import Path
HERE=Path(__file__).resolve().parent
spec=importlib.util.spec_from_file_location("gate",HERE/"verify-baseline-preservation.py")
gate=importlib.util.module_from_spec(spec);spec.loader.exec_module(gate)
ZIP=Path(os.environ.get("FOCUS_QA_BASELINE_ZIP",str(HERE.parent.parent/"student-focus-043-work/Student-Focus-v0.4.3-Source-QA.zip")))
@unittest.skipUnless(ZIP.is_file(),"Provide exact baseline zip via FOCUS_QA_BASELINE_ZIP; no fake check")
class GateTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):cls.b=gate.read_zip(ZIP)
    def candidate(self):return dict(self.b)
    def test_same(self):
        r=gate.analyze(self.b,self.candidate())
        self.assertEqual(r["disposition"],"UNCHANGED_CONTRACTS")
    def test_permission(self):
        a=self.candidate();n=gate.P+"AndroidManifest.xml"
        a[n]=a[n].replace(b"<queries>",b'<uses-permission android:name="android.permission.READ_CONTACTS"/><queries>')
        self.assertIn("source_manifest_top_security_declarations",[x["test"] for x in gate.analyze(self.b,a)["hard_blockers"]])
    def test_backup_enabled(self):
        a=self.candidate();n=gate.P+"AndroidManifest.xml"
        a[n]=a[n].replace(b'android:allowBackup="false"',b'android:allowBackup="true"')
        self.assertIn("source_manifest_app_security_attrs",[x["test"] for x in gate.analyze(self.b,a)["hard_blockers"]])
    def test_policy_xml(self):
        a=self.candidate();a[gate.P+"res/xml/device_admin.xml"]+=b"\n<!-- changed -->"
        self.assertIn("safety_policy_xml",[x["test"] for x in gate.analyze(self.b,a)["hard_blockers"]])
    def test_audio_asset(self):
        a=self.candidate();n=next(n for n in a if n.startswith(gate.P+"res/raw/"))
        a[n]+=b"m"
        self.assertIn("original_asset",[x["test"] for x in gate.analyze(self.b,a)["hard_blockers"]])
    def test_schema_mutation(self):
        a=self.candidate();n=gate.K+"SessionStore.kt"
        a[n]=a[n].replace(b"CREATE TABLE plans(id INTEGER PRIMARY KEY",b"CREATE TABLE plans(id INTEGER PRIMARY KEY AUTOINCREMENT")
        r=gate.analyze(self.b,a)
        self.assertIn("db_schema_or_identity_requires_explicit_migration",[x["test"] for x in r["hard_blockers"]])
    def test_db_name(self):
        a=self.candidate();n=gate.K+"FocusStore.kt"
        a[n]=a[n].replace(b"focus_private.db",b"lost_rules.db")
        self.assertIn("db_schema_or_identity_requires_explicit_migration",[x["test"] for x in gate.analyze(self.b,a)["hard_blockers"]])
    def test_narrow_core_change_requires_review(self):
        a=self.candidate();a[gate.K+"GuardService.kt"]+=b"\n// diagnostic reporting\n"
        r=gate.analyze(self.b,a)
        self.assertEqual(r["disposition"],"REVIEW")
        self.assertIn("protected_behavior_requires_independent_review",[x["test"] for x in r["needs_independent_review"]])
    def test_remove_existing_test(self):
        a=self.candidate();del a["tests/run-core-tests.sh"]
        self.assertIn("existing_tests_removed_requires_explanation",[x["test"] for x in gate.analyze(self.b,a)["hard_blockers"]])
    def test_ui_change(self):
        a=self.candidate();a[gate.K+"MainActivity.kt"]+=b"\n// appearance change\n"
        r=gate.analyze(self.b,a)
        self.assertEqual(r["hard_blockers"],[])
        self.assertIn(gate.K+"MainActivity.kt",r["changed_app_or_tools"])
if __name__=="__main__":unittest.main()
