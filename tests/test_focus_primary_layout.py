"""Source-level Focus setup hierarchy guard (not native viewport measurement)."""
from pathlib import Path
import unittest
ROOT=Path(__file__).resolve().parents[1]
SRC=ROOT/"app/src/main/java/com/shaanguard/studyfocus"
FOCUS=(SRC/"FocusPages.kt").read_text()
TIMER=FOCUS.split("fun focus(a:MainActivity)",1)[1].split("fun planner(",1)[0]
SETUP=TIMER.split("val modeButton=u.action",1)[1]
UI=(SRC/"UiKit.kt").read_text()
class FocusPrimaryLayout(unittest.TestCase):
    def test_primary_precedes_optional_duration_tools(self):
        # This ordering is common to all six themes, regardless of stepper/manual mode.
        self.assertLess(SETUP.index("body.addView(dial)"),SETUP.index("body.addView(primary)"))
        self.assertLess(SETUP.index("body.addView(primary)"),SETUP.index("body.addView(durationControls)"))
        self.assertLess(SETUP.index("body.addView(durationControls)"),SETUP.index("body.addView(customBtn)"))
        self.assertIn("durationControls.addView(presets)",SETUP)
        self.assertIn("if(manualOnly||stepper){u.gap(durationControls,4);durationControls.addView(adjustments)}",SETUP)
        self.assertIn("durationControls.visibility=if(isStopwatch)View.GONE else View.VISIBLE",SETUP)
        self.assertIn("return u.scroll(body)",TIMER)
    def test_no_action_size_reduction_or_timer_mutation(self):
        self.assertIn('minHeight=dp(49);minimumHeight=dp(49)',UI)
        self.assertEqual(SETUP.count("body.addView(primary)"),1)
        self.assertIn("if(startConfigured(a,draft))a.refreshTop()",SETUP)
        self.assertIn("primary.text=draft.startLabel()",SETUP)
        self.assertIn("ring.committed={saveLaunchDraft(a,draft)}",SETUP)
        self.assertIn("body.addView(protection)",SETUP)
        # Active timer emergency controls remain in the earlier branch.
        self.assertLess(TIMER.index("body.addView(focusActions(u,pause,end))"),TIMER.index("Minimal session view"))

if __name__=="__main__": unittest.main(verbosity=2)
