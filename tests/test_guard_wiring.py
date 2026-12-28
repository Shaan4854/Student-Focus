"""Static regression contracts only: these do not prove OS/YouTube behavior or battery usage."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parents[1]
S=(ROOT/'app/src/main/java/com/shaanguard/studyfocus/GuardService.kt').read_text()
G=(ROOT/'app/src/main/java/com/shaanguard/studyfocus/GranularClassifier.kt').read_text()
X=ET.parse(ROOT/'app/src/main/res/xml/guard_service.xml').getroot()
A='{http://schemas.android.com/apk/res/android}'
class GuardWiring(unittest.TestCase):
    def test_events_minimal(self):
        self.assertEqual(set(X.get(A+'accessibilityEventTypes').split('|')),{'typeWindowStateChanged','typeWindowsChanged'})
        self.assertEqual(X.get(A+'notificationTimeout'),'0')
        self.assertNotIn(A+'canPerformGestures',X.attrib)
        self.assertNotIn(A+'canTakeScreenshot',X.attrib)
    def test_no_injected_actions_or_private_text(self):
        for token in ['dispatchGesture','performGlobalAction','performAction(','event.source','event.text','e.text','n.text','n.contentDescription','takeScreenshot','WakeLock','FLAG_KEEP_SCREEN_ON']:
            self.assertNotIn(token,S+'\n'+G)
    def test_consent_and_recognized_shorts_only(self):
        self.assertIn('getBoolean("consented",false) && store.prefs.getBoolean("protection_enabled",false)',S)
        self.assertIn('pkg == GranularClassifier.YOUTUBE && active.any { it.mode == "SHORTS" }',S)
        self.assertIn('depth < 12',G); self.assertIn('96 - allocated',G)
    def test_role_or_window_uncertain_is_open(self):
        self.assertIn('if (excluded == null || Rules.isEssential(pkg,own)',S)
        self.assertIn('if (window == null) { forget(); return }',S)
        self.assertIn('!r.intersect(left,top,dm.widthPixels-right,dm.heightPixels-bottom)',S)
    def test_system_surfaces_exit(self):
        self.assertIn('it.type == Win.TYPE_INPUT_METHOD',S)
        self.assertIn('getSystemService(KeyguardManager::class.java).isKeyguardLocked',S)
        self.assertIn('if (intent?.action == Intent.ACTION_SCREEN_OFF) forget()',S)
        self.assertIn('GuardEdges.candidate(apps.size,w.isFocused,w.isInPictureInPictureMode)',S)
    def test_stale_touch_fallback(self):
        cleanup=S[S.index('private fun dismiss()'):S.index('override fun onInterrupt')]
        self.assertLess(cleanup.index('old.visibility = View.GONE'),cleanup.index('wm.removeViewImmediate(old)'))
        self.assertIn('FLAG_NOT_TOUCHABLE',cleanup); self.assertIn('wm.updateViewLayout(old,p)',cleanup)
        self.assertIn('wm.removeView(old)',cleanup)
    def test_shortcuts_are_user_controls(self):
        self.assertIn('button("Pause protection for 5 min",false) { pause() }',S)
        self.assertIn('button("Return to my home screen",true)',S)
    def test_single_phase_snapshot_and_barrier(self):
        self.assertEqual(S.count('SessionStore.snapshot(this)'),1)
        self.assertNotIn('SessionStore.active(this)',S)
        self.assertNotIn('SessionStore.nextBoundaryMs(this)',S)
        self.assertIn('spent >= next',S); self.assertIn('dismiss(); main.postDelayed(check,1L); return',S)
    def test_record_reset_generation_before_enqueue(self):
        g=S.index('val recordGeneration = store.interventionGeneration()')
        self.assertLess(g,S.index('worker.execute { runCatching { store.recordIntervention(pkg,rule.mode,recordGeneration) } }'))
if __name__ == '__main__': unittest.main()
