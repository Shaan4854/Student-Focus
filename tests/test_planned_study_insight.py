"""Source acceptance checks for the compact Insights comparison, not a UI/device test."""
from pathlib import Path
import unittest
S=Path(__file__).resolve().parents[1]/"app/src/main/java/com/shaanguard/studyfocus"
INSIGHTS=(S/"FocusPages.kt").read_text().split("fun insights(",1)[1].split("fun finishExport(",1)[0]
class PlannedStudyInsight(unittest.TestCase):
    def test_separate_plan_and_actual_sources(self):
        self.assertIn("val zone=ZoneId.systemDefault();val now=LocalDate.now(zone)", INSIGHTS)
        self.assertIn("now!=LocalDate.now(newZone)", INSIGHTS)
        self.assertIn("SessionStore.lastWeek(a,now)", INSIGHTS)
        self.assertIn("PlannedStudyMinutes.forDay(SessionStore.timetable(a).map", INSIGHTS)
        row=INSIGHTS.split("val planToday=",1)[1].split("val exam=",1)[0]
        self.assertIn("now.dayOfWeek.value",row)
        self.assertIn("dateLabel(now)",row)
        self.assertIn("planToday.minutes * 60_000L",row)
        self.assertIn("amount(daily.getValue(now))",row)
        self.assertIn("clock min, overlaps once",row)
        self.assertIn("Logged by finish date, not by slot.",row)
        self.assertIn("No planned minutes were inferred.",row)
        self.assertIn('a.navigate("plan")',row)
        for prohibited in ("100L*","SessionStore.start","SessionStore.addBlock","UsageReader","postDelayed"):
            self.assertNotIn(prohibited,row)
    def test_unchanged_usage_scope(self):
        self.assertIn("App usage today",INSIGHTS)
        self.assertIn("UsageReader.today(a.applicationContext)",INSIGHTS)
        self.assertIn("This is separate from study time and isn’t stored or exported.",INSIGHTS)
if __name__ == "__main__":
    unittest.main()
