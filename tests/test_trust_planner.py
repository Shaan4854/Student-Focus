"""Source wiring and exact SQLite predicate behavior. Not Android-device UX proof."""
from pathlib import Path
import re
import sqlite3
import unittest
ROOT=Path(__file__).resolve().parents[1]
SRC=ROOT/'app/src/main/java/com/shaanguard/studyfocus'
MAIN=(SRC/'MainActivity.kt').read_text()
PLAN=(SRC/'FocusPages.kt').read_text()
STORE=(SRC/'SessionStore.kt').read_text()
EDITOR=MAIN.split('private fun ruleEditor(',1)[1].split('private fun ruleChanged()',1)[0]

class TrustPlanner(unittest.TestCase):
    def test_authoritative_health_and_event_bound_status(self):
        self.assertIn("return ProtectionStatus.read(this,knownRules,focus.getOrNull(),focusKnown=focus.isSuccess",MAIN)
        self.assertIn("fun showProtectionDiagnostics()",MAIN)
        self.assertIn("if(s.rulesKnown)",MAIN)
        self.assertIn("Last confirmed intervention:",MAIN)
        self.assertIn("bindLivePageRefresh",MAIN)
        self.assertIn("fresh.nextBoundaryMillis",MAIN)
        self.assertIn("state.nextBoundaryMillis",MAIN)
        # Reminder of per-rule evidence and independent actual state; not permission changes.
        diagnostic=MAIN.split("fun showProtectionDiagnostics()",1)[1].split("private fun accessSettingsHelp",1)[0]
        self.assertNotIn("putBoolean(",diagnostic)
        self.assertNotIn("setInterruptionFilter",diagnostic)
        self.assertIn('Settings.ACTION_APPLICATION_DETAILS_SETTINGS',diagnostic)
        self.assertIn('Uri.fromParts("package",packageName,null)',diagnostic)
        self.assertIn("Permission on is not proof",diagnostic)

    def test_context_and_explicit_template_commit(self):
        chooser=MAIN.split("private fun chooseBoundaryTemplate()",1)[1].split("private data class AppChoice",1)[0]
        self.assertIn("appPicker",chooser)
        self.assertNotIn("saveRule",chooser)
        self.assertIn("Review before saving",EDITOR)
        self.assertIn("This is a draft, not active protection",EDITOR)
        template=EDITOR.split("templateButton.setOnClickListener",1)[1].split("body.addView(ruleEnabled)",1)[0]
        self.assertNotIn("store.",template)
        self.assertIn("choice.focusOnly",template)
        save=EDITOR.rsplit("d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{",1)[1]
        self.assertLess(save.index("mode in ContentRules.fields && !consent.isChecked"),save.index("store.saveRule(updated)"))
        self.assertLess(save.index("schedule.apply"),save.index("store.saveRule(updated)"))
        self.assertNotIn("setPrefs",save)

    def test_planner_explicit_start_and_stale_guard(self):
        exam=PLAN.split("private fun startExamBlock",1)[1].split("private fun startWeeklyBlock",1)[0]
        weekly=PLAN.split("private fun startWeeklyBlock",1)[1].split("private fun editExamPlan",1)[0]
        for block in (exam,weekly):
            self.assertIn("if(current!=p)",block)
            self.assertIn('if(startConfigured(a,StudyLaunchPlan.normalized("Countdown"',block)
            self.assertIn('else if(SessionStore.snapshot(a)!=null)a.navigate("focus")',block)
        start=PLAN.split("internal fun startConfigured",1)[1].split("internal fun chooseSubject",1)[0]
        self.assertIn("if(!SessionStore.start(",start)
        self.assertIn("A session is already running.",start)
        self.assertIn("SessionStore.updatePlan(a,p,",PLAN)
        self.assertIn("SessionStore.updateBlock(a,p,",PLAN)
        self.assertIn("listOf(1..4,5..7)",PLAN)
        self.assertIn("minimumWidth=u.dp(48)",PLAN)
        self.assertIn('putInt("focus_plan_day",chosenDay)',PLAN)
        self.assertIn("PlannerOverlap.overlaps",PLAN)
        self.assertIn('setPositiveButton("Save anyway")',PLAN)
        self.assertIn("no timer starts automatically",PLAN)

    def test_parameterized_update_preserves_id_journal_and_capacity(self):
        db=sqlite3.connect(":memory:")
        self.addCleanup(db.close)
        for statement in re.findall(r'db.execSQL\("(CREATE [^"]+)"',STORE):
            db.execute(statement)
        db.execute("INSERT INTO journal VALUES(?,?,?,?,?,?,?,?)",("old-session",1,2,"2026-12-01","Original","Countdown",60000,"Completed"))
        for i in range(1,51):
            db.execute("INSERT INTO plans VALUES(?,?,?,?)",(i,"Maths", "2027-03-09",25))
            db.execute("INSERT INTO weekly VALUES(?,?,?,?,?)",(i,"Maths",1,900,25))
        before=db.execute("SELECT * FROM journal").fetchall()
        plan_method=STORE.split("fun updatePlan(",1)[1].split("fun removePlan(",1)[0]
        slot_method=STORE.split("fun updateBlock(",1)[1].split("fun removeBlock(",1)[0]
        p_where=re.search(r'"(id=\? AND subject=\? AND day=\? AND goal=\?)"',plan_method).group(1)
        w_where=re.search(r'"(id=\? AND subject=\? AND weekday=\? AND at_min=\? AND length=\?)"',slot_method).group(1)
        for method in (plan_method,slot_method):
            self.assertIn('check(changed==1)',method)
            self.assertIn('expected.id.toString()',method)
            self.assertNotIn(".delete(",method)
            self.assertNotIn("insertOrThrow",method)
        p_sql="UPDATE plans SET subject=?,day=?,goal=? WHERE "+p_where
        w_sql="UPDATE weekly SET subject=?,weekday=?,at_min=?,length=? WHERE "+w_where
        self.assertEqual(db.execute(p_sql,("A's calculus","2027-03-10",37,"1","Maths","2027-03-09","25")).rowcount,1)
        self.assertEqual(db.execute(w_sql,("A's calculus",5,1320,37,"2","Maths","1","900","25")).rowcount,1)
        self.assertEqual(db.execute("SELECT * FROM plans WHERE id=1").fetchone(),(1,"A's calculus","2027-03-10",37))
        self.assertEqual(db.execute("SELECT * FROM weekly WHERE id=2").fetchone(),(2,"A's calculus",5,1320,37))
        # A stale dialog must not silently overwrite the changed row, including at capacity.
        self.assertEqual(db.execute(p_sql,("stale","2027-03-11",40,"1","Maths","2027-03-09","25")).rowcount,0)
        self.assertEqual(db.execute(w_sql,("stale",6,1430,40,"2","Maths","1","900","25")).rowcount,0)
        self.assertEqual(db.execute("SELECT COUNT(*) FROM plans").fetchone(),(50,))
        self.assertEqual(db.execute("SELECT COUNT(*) FROM weekly").fetchone(),(50,))
        self.assertEqual(db.execute("SELECT * FROM journal").fetchall(),before)

if __name__=="__main__":unittest.main()
