"""Host-side rule-editor wiring regressions; not substitutes for device/TalkBack checks."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN = (ROOT / "app/src/main/java/com/shaanguard/studyfocus/MainActivity.kt").read_text()
EDITOR = MAIN.split("private fun ruleEditor(", 1)[1].split("private fun ruleChanged()", 1)[0]
HELPER = MAIN.split("private fun confirmRuleDeletion(", 1)[1].split("private fun ruleEditor(", 1)[0]
SAVE = EDITOR.rsplit("d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{", 1)[1]


class RuleRecovery(unittest.TestCase):
    def test_only_existing_enabled_field_rules_can_be_revoked_without_new_consent(self):
        self.assertIn("r!=null && r.enabled && r.mode in ContentRules.fields && !ruleEnabled.isChecked", EDITOR)
        revocation, standard = SAVE.split("val mode=modes[spin.selectedItemPosition].first", 1)
        self.assertIn("if(r!=null && disablingSavedField())", revocation)
        self.assertIn("store.turnOffSavedRule(r)", revocation)
        for edited in ("targets.text", "focus.isChecked", "consent.isChecked", "Rule(id=", "clearRules", "deleteRule"):
            self.assertNotIn(edited, revocation)
        self.assertIn("return@setOnClickListener", revocation)
        self.assertLess(standard.index("mode in ContentRules.fields && !consent.isChecked"), standard.index("store.saveRule(updated)"))
        self.assertLess(standard.index("!ContentRules.valid(updated)"), standard.index("store.saveRule(updated)"))

    def test_saved_rule_release_is_exact_and_one_way(self):
        store = (ROOT / "app/src/main/java/com/shaanguard/studyfocus/FocusStore.kt").read_text()
        release=store.split("fun turnOffSavedRule(",1)[1].split("fun deleteRule(",1)[0]
        self.assertIn("!expected.enabled",release)
        self.assertIn("expected.mode !in ContentRules.fields",release)
        self.assertIn('ContentValues(1).apply{put("enabled",0)}',release)
        for field in ("id","pkg","label","mode","minutes","delay_secs","start_min","end_min","days","during_focus","target"):
            self.assertIn(field+"=?",release)
        self.assertIn("AND enabled=1 AND",release)
        self.assertIn("if(count!=1)return false",release)
        self.assertLess(release.index("if(count!=1)return false"),release.index("changed()"))
        self.assertNotIn("saveRule(",release)
        self.assertNotIn("delete(",release)
        save=store.split("fun saveRule(",1)[1].split("fun turnOffSavedRule(",1)[0]
        self.assertIn("Rules.validate(rule, app.packageName)",save)

    def test_user_can_cancel_and_reenable_requires_fresh_consent(self):
        self.assertIn('setNegativeButton("Cancel",null)', EDITOR)
        opt = EDITOR.split("ruleEnabled.setOnCheckedChangeListener", 1)[1].split("d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener", 1)[0]
        self.assertNotIn("store.", opt)  # Toggle changes only the draft; nothing saved until its explicit button.
        self.assertIn("consent.isChecked=false", opt)
        self.assertIn("if(field&&!turnOff)View.VISIBLE else View.GONE", opt)
        self.assertIn('if(turnOff)"Turn off rule" else "Save"', opt)
        self.assertIn("other edits are not applied", opt)

    def test_unsupported_rules_can_be_kept_or_deleted_individually(self):
        branch = EDITOR.split("modes.none{it.first==r.mode}", 1)[1].split("val spin=Spinner", 1)[0]
        self.assertIn('setNegativeButton("Keep",null)', branch)
        self.assertIn('setPositiveButton("Remove rule…")', branch)
        self.assertIn("confirmRuleDeletion(r,", branch)
        self.assertNotIn("store.", branch)
        self.assertIn('setNegativeButton("Keep",null).setPositiveButton("Delete")', HELPER)
        self.assertEqual(re.findall(r"store\.(\w+)\(", HELPER), ["deleteRule"])
        self.assertIn("store.deleteRule(rule.id)", HELPER)
        self.assertIn("Unavailable in this build · tap to manage", MAIN)

if __name__ == "__main__":
    unittest.main()
