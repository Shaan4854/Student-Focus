"""Static wiring checks: not evidence of native layout, animation or power use."""
from pathlib import Path
import unittest
ROOT=Path(__file__).resolve().parents[1]
SRC=ROOT/"app/src/main/java/com/shaanguard/studyfocus"
MAIN=(SRC/"MainActivity.kt").read_text()
FOCUS=(SRC/"FocusPages.kt").read_text()
TODAY=MAIN.split("private fun studyTodayPage(",1)[1].split("private fun ruleSummary(",1)[0]
TIMER=FOCUS.split("fun focus(a:MainActivity)",1)[1].split("fun planner(",1)[0]
INSIGHTS=FOCUS.split("fun insights(",1)[1].split("fun finishExport(",1)[0]
class DashboardContract(unittest.TestCase):
    def test_study_first_and_local_updates(self):
        self.assertIn("todayPage():View=studyTodayPage()",MAIN.replace(" ",""))
        self.assertIn("themedTodayPage():View=studyTodayPage()",MAIN.replace(" ",""))
        order = [TODAY.index("c.addView("+v+")") for v in ("hero","subject","primary","edit","protection")]
        self.assertEqual(order,sorted(order))
        self.assertEqual(TODAY.count("c.addView(primary)"),1)
        self.assertIn("bindLivePageRefresh(::update)",TODAY)
        self.assertIn("focusKnown=liveKnown,rulesReadRevision=cachedRulesRevision",TODAY)
        self.assertIn('ui.action("Protection",false){showProtectionDiagnostics()}',TODAY)
        self.assertIn('currentStatus?.headline?:"Unverified"',TODAY)
        self.assertIn("rulesReadRevision=statusRevision",TIMER)
        self.assertIn('u.action("Protection",false){a.showProtectionDiagnostics()}',TIMER)
        self.assertIn("primary.isEnabled=liveKnown",TODAY)
        self.assertIn("startConfigured(this,draft)",TODAY)
        self.assertIn("resumeIfCurrent(this,active.id,active.sequence)",TODAY)
        self.assertIn('if(active.paused)"Resume session" else "Open session"',TODAY)

    def test_secondary_surfaces_and_saved_alternative(self):
        for token in ("SessionStore.lastWeek","SessionStore.dayCount","SessionStore.entries",
                      "SessionStore.plans","SessionStore.timetable","StudyLaunchPlan.lastStarted",
                      "suggestPanel","presetButtons","Study history & badges"):
            self.assertNotIn(token,TODAY)
        self.assertIn('ui.action("Edit timer",false){navigate("focus")}',TODAY)
        self.assertIn("StudyLaunchPlan.lastStarted(prefs.all)",TIMER)
        self.assertIn("repeatLast.visibility=if(recent?.sameSession(draft)==false)View.VISIBLE else View.GONE",TIMER)
        self.assertIn("val plan=recent ?: return@action",TIMER)
        self.assertIn("startConfigured(a,plan)",TIMER)
        self.assertIn("repeatLast.isEnabled=primary.isEnabled",TIMER)
        self.assertIn("SessionStore.dayCount(a,day)",INSIGHTS)
        self.assertIn("primary.contentDescription",TODAY)
        self.assertIn('subject.contentDescription="Change subject. "+draft.subject',TODAY)

    def test_active_recovery_and_accessibility(self):
        self.assertLess(TIMER.index('body.addView(focusActions(u,pause,end))'),TIMER.index('Minimal session view'))
        self.assertIn("if(!manualOnly)ring.progress(fraction,false)",TIMER)
        ring=FOCUS.split("fun progress(f:Float",1)[1].split("private fun radius()",1)[0]
        self.assertLess(ring.index("animation?.cancel();animation=null"),ring.index("abs(to-shown)"))
        self.assertIn("shown=motionTarget;invalidate()",FOCUS)
        ticker=FOCUS.split("private class VisibleTicker",1)[1].split("private fun segmented",1)[0]
        self.assertIn("!hasWindowFocus()",ticker)
        self.assertIn("onWindowFocusChanged",ticker)
        self.assertIn("checkpointVisible(a)",TIMER)
        self.assertIn("showStatus(current,result.isSuccess)",TIMER)
        self.assertNotIn("setSystemUiVisibility",TIMER)
        self.assertNotIn("FLAG_KEEP_SCREEN_ON",TIMER)
    def test_real_metrics_no_pseudo_recommendations(self):
        for method in ("SessionStore.lastWeek","SessionStore.resultCounts","SessionStore.timetable","SessionStore.plans","SessionStore.retentionDeferred"):
            self.assertIn(method,INSIGHTS)
        self.assertIn("Logged by finish date, not by slot.",INSIGHTS)
        self.assertIn("not a measure of study success",INSIGHTS)
        self.assertIn('Select a day',INSIGHTS)
        self.assertIn("SessionStore.filteredEntries",FOCUS)
        planner=FOCUS.split("private fun addPlanner(",1)[1].split("private fun editWeeklySlot(",1)[0]
        self.assertIn("inputs=plans.map{ExplicitExamBlock(it.subject,it.day,it.goalMinutes)}",planner)
        self.assertIn("explicitUpcomingExam(today,inputs)",planner)
        self.assertIn('getBoolean(StudyLaunchPlan.SUGGEST_PREF,true)',planner)
        self.assertIn('putBoolean(StudyLaunchPlan.SUGGEST_PREF,false)',planner)
        self.assertIn('current!=proposal||SessionStore.snapshot(a)!=null',planner)
        self.assertIn('saveLaunchDraft(a,proposal.plan());a.navigate("today")',planner)
        self.assertIn('option("Study suggestions"',MAIN)

if __name__=='__main__': unittest.main(verbosity=2)
