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
        self.assertLess(TODAY.index('c.addView(protection)'),TODAY.index('c.addView(hero)'))
        self.assertIn("bindLivePageRefresh(::update)",TODAY)
        self.assertIn("focusKnown=liveKnown,rulesReadRevision=cachedRulesRevision",TODAY)
        self.assertIn('ui.action("Protection",false){showProtectionDiagnostics()}',TODAY)
        self.assertIn("rulesReadRevision=statusRevision",TIMER)
        self.assertIn('u.action("Protection",false){a.showProtectionDiagnostics()}',TIMER)
        self.assertIn("primary.isEnabled=liveKnown",TODAY)
        self.assertIn("StudyLaunchPlan.lastStarted(prefs.all)",TODAY)
        self.assertIn("startConfigured(this,draft)",TODAY)
        self.assertIn("startConfigured(this,plan)",TODAY)
        self.assertIn("resumeIfCurrent(this,active.id,active.sequence)",TODAY)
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
        self.assertIn("Saved sessions are not linked to individual slots",INSIGHTS)
        self.assertIn("not a measure of study success",INSIGHTS)
        self.assertIn('Select a day',INSIGHTS)
        self.assertIn("SessionStore.filteredEntries",FOCUS)
        self.assertIn("StudyLaunchPlan.SUGGEST_PREF",TODAY)
        self.assertIn("suggestion=explicitUpcomingExam",TODAY)

if __name__=='__main__': unittest.main(verbosity=2)
