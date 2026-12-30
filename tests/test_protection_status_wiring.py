"""Source-level integration invariants: no inference of retail enforcement or Android runtime."""
from pathlib import Path
import unittest
ROOT=Path(__file__).resolve().parents[1]/"app/src/main/java/com/shaanguard/studyfocus"
G=(ROOT/"GuardService.kt").read_text()
M=(ROOT/"ProtectionState.kt").read_text()
A=(ROOT/"ProtectionStatus.kt").read_text()
P=(ROOT/"Platform.kt").read_text()

class ProtectionStatusWiring(unittest.TestCase):
    def test_service_load_is_distinct_from_connection(self):
        load=G[G.index("private fun reload()"):G.index("/** Root package metadata")]
        self.assertIn("ProtectionRuntime.loading(protectionToken,revision)",load)
        self.assertIn("ProtectionRuntime.loaded(protectionToken,revision,next.isSuccess)",load)
        self.assertIn("byPkg = next.getOrDefault(emptyMap())",load)
        self.assertIn("current === this && loadId == serial",load)
        self.assertIn("protectionToken = ProtectionRuntime.connect()",G)
        self.assertIn("ProtectionRuntime.disconnect(protectionToken)",G)
    def test_live_claim_requires_visible_attached_panel(self):
        evidence=G[G.index("internal fun attachedInterventionRuleId()"):G.index("private const val BASE")]
        self.assertIn("Looper.myLooper() != Looper.getMainLooper()",evidence)
        self.assertIn("overlay.isAttachedToWindow",evidence)
        self.assertIn("overlay.visibility == View.VISIBLE",evidence)
        self.assertIn("service.allowed() && service.interactive()",evidence)
        show=G[G.index("private fun show("):G.index("private fun pause()")]
        confirm=show[show.index("fun confirmAttachment()"):show.index("scroller.addOnAttachStateChangeListener")]
        self.assertIn("current !== this || view !== scroller || !scroller.isAttachedToWindow",confirm)
        self.assertIn("scroller.visibility != View.VISIBLE) return",confirm)
        self.assertIn("ProtectionRuntime.attached(protectionToken,rule.id",confirm)
        self.assertIn("override fun onViewAttachedToWindow(v: View) { confirmAttachment() }",show)
        self.assertIn("if (view === v) ProtectionRuntime.detached",show)
        self.assertIn("if (scroller.isAttachedToWindow)",show)
        dismiss=G[G.index("private fun dismiss()"):G.index("override fun onInterrupt")]
        self.assertIn("interventionRuleId = null",dismiss)
        self.assertIn("ProtectionRuntime.detached(protectionToken)",dismiss)
        self.assertIn("FLAG_NOT_TOUCHABLE",dismiss)
        self.assertGreater(dismiss.index("ProtectionRuntime.detached(protectionToken)"),dismiss.index("FLAG_NOT_TOUCHABLE"))
        self.assertLess(dismiss.index("old.visibility = View.GONE"),dismiss.index("ProtectionRuntime.detached(protectionToken)"))
    def test_adapter_reads_existing_authorities_and_no_writes(self):
        self.assertIn("Platform.protectionAccessibilityEvidence(context)",A)
        self.assertIn("boundListed=permissionEvidence.boundListed",A)
        self.assertIn("UsageReader.hasAccess(context)",A)
        self.assertIn("ProtectionRuntime.snapshot",A)
        self.assertIn("GuardService.attachedInterventionRuleId()",A)
        self.assertIn('prefs.getLong(FocusStore.RULES_REVISION,0L)',A)
        for forbidden in ("prefs.edit(", "queryEvents(", "startActivity(", "Handler(", "postDelayed(", "Timer(", "registerReceiver", "AccessibilityNodeInfo", "java.net.", "HttpURLConnection"):
            self.assertNotIn(forbidden,A+M)
    def test_access_state_is_same_os_query_for_all_ui(self):
        self.assertIn("protectionAccessibilityPermission(context) == ProtectionPermission.GRANTED",P)
        self.assertIn("getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)",P)
        self.assertIn("ProtectionPermission.UNKNOWN",P)
        self.assertIn("Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)",P)
        self.assertIn("guard.packageName, guard.className",P)
        self.assertIn("AccessibilityGrantEvidence(selection,listed)",P)
        # This is solely a normal Android read, not a grant, automation or bypass.
        self.assertNotIn("Settings.Secure.put",P)
        self.assertNotIn("WRITE_SECURE_SETTINGS",P+M)
        self.assertNotIn("android:accessibilityTool",P+M)
    def test_guard_role_recovery_still_explicit(self):
        self.assertIn('button("Return to my home screen",true)',G)
        self.assertIn('button("Emergency pause now · 5 min",false) { pause() }',G)
        self.assertIn('button("Let me reach search · 20s"',G)
        self.assertIn('if (window == null) {',G)
        self.assertIn('GuardEdges.candidate(apps.size,w.isFocused,w.isInPictureInPictureMode)',G)
        self.assertIn("if (excluded == null || Rules.isEssential(pkg,own)",G)
if __name__=="__main__": unittest.main()
