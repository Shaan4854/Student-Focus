"""Source contracts: evidence labels never alter window proof, no new authority or persistence."""
import re
from pathlib import Path
import unittest
S=Path(__file__).resolve().parents[1]/"app/src/main/java/com/shaanguard/studyfocus"
G=(S/"GuardService.kt").read_text()
U=(S/"MainActivity.kt").read_text()
P=(S/"GuardDiagnosticProbe.kt").read_text()

def between(a,b): return G[G.index(a):G.index(b)]

class ProbeWiring(unittest.TestCase):
    def test_probe_only_has_enum_state(self):
        self.assertIn("var latest: GuardProbeReason? = null",P)
        self.assertEqual(len(re.findall(r"\bvar\s",P)),1)
        for token in ("import ", "SharedPreferences", "SystemClock", "Handler", "postDelayed", "android.", "packageName", "println(", "Log.", "File(", "http", "List<", "Map<", "Array<"):
            self.assertNotIn(token,P)
    def test_exact_probe_entry_causality(self):
        self.assertIn("if (pkg == null || byPkg[pkg].isNullOrEmpty()) { forget(); return }",G)
        self.assertIn("evaluate(allowRecovery, probeEntry = true)",G)
        self.assertEqual(G.count("probeEntry = true"),1)
        self.assertIn("probeEntry: Boolean = false",G)
        self.assertIn("if (capture && latest != null) latest = reason",P)
    def test_in_app_signal_separates_subscription_failure_from_no_interruption(self):
        ev=between("private fun evaluate(", "private fun usage(")
        self.assertIn("evaluate(targetSignal = true)",G)
        self.assertIn("checks.isNotEmpty() && !granular -> GuardProbeReason.CONTENT_EVENTS_UNAVAILABLE",ev)
        self.assertIn("checks.isNotEmpty() -> GuardProbeReason.SCREEN_NOT_MATCHED",ev)
        self.assertLess(ev.index("if (window == null)"),ev.index("record(reason,probeEntry || targetSignal)"))
        self.assertIn("proof(pkg, if (granular) checks else emptyList(), probeEntry)",ev)
        self.assertNotIn("proof(pkg, if (granular) checks else emptyList(), probeEntry || targetSignal)",ev)
        self.assertIn("(CONTENT or Event.TYPE_VIEW_SELECTED)",G)
        self.assertNotIn("Event.TYPE_VIEW_SCROLLED",G)
        self.assertNotIn("Event.TYPE_VIEW_TEXT_CHANGED",G)

    def test_all_failure_predicates_fail_open(self):
        proof=between("private fun proof(", "private fun evaluate(")
        for token in ("NO_WINDOWS","WINDOW_COUNT","FOREIGN_OVERLAY","SYSTEM_OR_KEYBOARD","NOT_FOCUSED","ROOT_UNAVAILABLE","PACKAGE_MISMATCH","WINDOW_ID_MISMATCH","UNSAFE_BOUNDS"):
            self.assertIn("return reject(GuardProbeReason."+token+")",proof)
        self.assertIn("GuardDiagnosticProbe.record(reason,probeEntry); return null",proof)
        self.assertRegex(G,r"if \(window == null\) \{[\s\S]*?inconclusiveSelectiveRecheck\(\)\s*forget\(\)\s*if \(allowRecovery\) retryWindowOnce\(pkg, awaitSignal = targetSignal && granular\)\s*return")
    def test_lifecycle_clear(self):
        for method,end in (("private fun reload()", "/** Root package metadata"),("override fun onServiceConnected()", "override fun onSharedPreferenceChanged("),("override fun onInterrupt()", "private fun healthChanged(")):
            self.assertIn("GuardDiagnosticProbe.clear()",between(method,end))
        self.assertIn('if (key == "consented" || key == "protection_enabled") GuardDiagnosticProbe.clear()',G)
        self.assertIn("if (current === this) { GuardDiagnosticProbe.clear(); invalidateUsage()",G)
    def test_positive_evidence_only_when_attached(self):
        show=between("private fun show(", "private fun pause()")
        self.assertIn("val sameIntervention = showing == id && prior?.isAttachedToWindow == true",show)
        confirm=show[show.index("fun confirmAttachment()"):show.index("scroller.addOnAttachStateChangeListener")]
        self.assertIn("current !== this || view !== scroller || !scroller.isAttachedToWindow",confirm)
        self.assertIn("scroller.visibility != View.VISIBLE) return",confirm)
        self.assertIn("ProtectionRuntime.attached(protectionToken,rule.id",confirm)
        self.assertIn("override fun onViewAttachedToWindow(v: View) { confirmAttachment() }",show)
        self.assertIn("if (scroller.isAttachedToWindow)",show)
        self.assertIn("else GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_PENDING)",show)
        self.assertNotIn("GuardDiagnosticProbe", (S/"ProtectionStatus.kt").read_text())
    def test_ui_is_only_explicit_start_stop_and_honest_copy(self):
        self.assertEqual(U.count("GuardDiagnosticProbe.begin()"),1)
        self.assertEqual(U.count("GuardDiagnosticProbe.clear()"),1)
        self.assertIn('applyText(control,if(displayedActive)"Stop and clear test" else "Start local test")',U)
        self.assertIn("if(active==displayedActive)",U)
        self.assertIn("if(active) GuardDiagnosticProbe.clear() else GuardDiagnosticProbe.begin()",U)
        self.assertIn("This is not live blocking status.",U)
        self.assertIn("This test records no app names, content, timestamps or history.",U)
        self.assertNotIn("GuardDiagnosticProbe.begin()",G)
if __name__=="__main__":unittest.main()
