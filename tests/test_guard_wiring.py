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
    def test_wake_and_required_callback_failure_are_fail_open(self):
        gate=S[S.index("private fun allowed()"):S.index("private fun reload()")]
        self.assertIn('private fun allowed() = try {',gate)
        self.assertIn('store.prefs.getBoolean("consented",false) && store.prefs.getBoolean("protection_enabled",false)',gate)
        self.assertEqual(gate.count('catch (_: RuntimeException) { false }'),2)
        self.assertIn('addAction(Intent.ACTION_SCREEN_ON)',S)
        self.assertIn('if (!connected || current?.receiver !== this) return',S)
        self.assertIn('if (!main.postDelayed(check,1L)) forget()',S)
        self.assertIn('if (next != Long.MAX_VALUE && !main.postDelayed(check,',S)
        self.assertIn('if (!runCatching { main.postDelayed(inspect,',S)
        stop=S[S.index('private fun stopInternal()'):S.index('private fun healthChanged()')]
        self.assertLess(stop.index('forget(); main.removeCallbacksAndMessages(null)'),stop.index('healthChanged()'))
    def test_no_injected_actions_or_private_text(self):
        for token in ['dispatchGesture','performGlobalAction','performAction(','event.source','event.text','e.text','n.text','n.contentDescription','takeScreenshot','WakeLock','FLAG_KEEP_SCREEN_ON']:
            self.assertNotIn(token,S+'\n'+G)
    def test_consent_and_recognized_shorts_only(self):
        self.assertIn('getBoolean("consented",false) && store.prefs.getBoolean("protection_enabled",false)',S)
        self.assertIn('pkg == GranularClassifier.YOUTUBE && active.any { it.mode == "SHORTS" }',S)
        self.assertIn('depth >= 12 && count != 0',G); self.assertIn('96 - allocated',G)
    def test_role_or_window_uncertain_is_open(self):
        self.assertIn('if (excluded == null || Rules.isEssential(pkg,own)',S)
        self.assertRegex(S, r'if \(window == null\) \{[\s\S]*?inconclusiveSelectiveRecheck\(\)\s*forget\(\)\s*if \(allowRecovery\) retryWindowOnce\(pkg, awaitSignal = targetSignal && granular\)\s*return')
        self.assertIn('!r.intersect(left,top,dm.widthPixels-right,dm.heightPixels-bottom)',S)
    def test_system_surfaces_exit(self):
        self.assertIn('it.type == Win.TYPE_INPUT_METHOD',S)
        self.assertIn('getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false',S)
        self.assertIn('if (intent?.action == Intent.ACTION_SCREEN_OFF) forget()',S)
        self.assertIn('GuardEdges.candidate(apps.size,w.isFocused,w.isInPictureInPictureMode)',S)
    def test_stale_touch_fallback(self):
        cleanup=S[S.index('private fun dismiss()'):S.index('override fun onInterrupt')]
        self.assertLess(cleanup.index('old.visibility = View.GONE'),cleanup.index('wm.removeViewImmediate(old)'))
        self.assertIn('FLAG_NOT_TOUCHABLE',cleanup); self.assertIn('wm.updateViewLayout(old,p)',cleanup)
        self.assertIn('wm.removeView(old)',cleanup)
    def test_shortcuts_are_user_controls(self):
        self.assertIn('button("Pause all protection for 5 min",false) { pause() }',S)
        self.assertIn('button("Return to my home screen",true)',S)
    def test_home_only_escape_and_expiry(self):
        self.assertIn('if (rule.mode == "YT_HOME") button("Let me reach search · 20s"',S)
        self.assertEqual(S.count('GuardEdges.homeGraceLeft('),1)
        block=S[S.index('"YT_HOME" -> {'):S.index('in ContentRules.fields -> rule.id')]
        for v in ('GuardEdges.homeGraceLeft(pkg, youtubeHomeGraceUntil, nowMono)', 'boundary(grace)', 'window.content.home && grace == 0L'):
            self.assertIn(v,block)
        self.assertIn('youtubeHomeGraceUntil = 0L',S[S.index('private fun forget()'):S.index('private data class WindowProof')])
    def test_bounded_recovery_and_subscription(self):
        retry=S[S.index('private fun retryWindowOnce('):S.index('private fun invalidateUsage()')]
        self.assertIn('discover(allowRecovery = false)',retry)
        self.assertIn('postDelayed(task, 240L)',retry)
        self.assertIn('if (allowRecovery) retryWindowOnce(pkg, awaitSignal = targetSignal && granular)',S)
        self.assertIn('granularListening = enable && applied',S)
        self.assertIn('proof(pkg, if (granular) checks else emptyList(), probeEntry)',S)
    def test_single_phase_snapshot_and_barrier(self):
        self.assertEqual(S.count('SessionStore.snapshot(this)'),1)
        self.assertNotIn('SessionStore.active(this)',S)
        self.assertNotIn('SessionStore.nextBoundaryMs(this)',S)
        self.assertIn('spent >= next',S); self.assertIn('dismiss(); if (!main.postDelayed(check,1L)) forget(); return',S)
    def test_strict_work_phase_stays_opt_in_and_uses_existing_deadline(self):
        self.assertIn('store.prefs.getBoolean(StrictFocus.PREF, false)',S)
        self.assertIn('if (focusScoped || strictRequested) SessionStore.snapshot(this)',S)
        self.assertIn('StrictFocus.work(strictRequested, true, it.paused, it.phase.rest',S)
        self.assertIn('if (focus != null && !focus.paused) boundary(focus.phase.remaining.coerceAtLeast(1L))',S)
        self.assertIn('"session_seq",StrictFocus.PREF -> {',S)
        self.assertIn('sameIntervention && showingStrictWork == strictWork',S)
        self.assertIn('var countOnAttach = !sameIntervention',S)
        self.assertIn('if (countOnAttach) {',S)
        self.assertLess(S.index('countOnAttach = false'), S.index('worker.execute { runCatching { store.recordIntervention'))
    def test_strict_recovery_and_reflection(self):
        self.assertIn('button("Emergency pause now · 5 min",false) { pause() }',S)
        self.assertIn('button("Return to my home screen",true)',S)
        self.assertIn('if (reflection.confirm(now)) {\n                    pause()',S)
        self.assertIn('main.postDelayed(ready, StrictFocus.REFLECTION_MS)',S)
        self.assertIn('cancel = button("Keep studying",false) { reset() }',S)
        self.assertIn('if (view === scroller && showingStrictWork == strictWork)',S)
        self.assertIn('if (view === scroller && scroller.isAttachedToWindow) act()',S)
        dismiss=S[S.index('private fun dismiss()'):S.index('override fun onInterrupt')]
        self.assertIn('reflectionUpdate?.let { main.removeCallbacks(it) }; reflectionUpdate = null',dismiss)
        self.assertIn('showingStrictWork=null',dismiss)
        self.assertNotIn('pause()',S[S.index('val ready = Runnable {'):S.index('reflectionUpdate = ready')])
    def test_usage_evidence_revalidated_in_real_guard(self):
        usage=S[S.index('private fun usage('):S.index('private fun dp(')]
        self.assertIn('usageState.request(date, UsageReader.hasAccess(this), midnight, retryUnknown, now)', usage)
        self.assertIn('current === this && observed == pkg && usageState.accept(serial,at,v)', usage)
        self.assertIn('return usageState.estimate(now)', usage)
        self.assertIn('retryUnknown = probeEntry || targetSignal || usageSignal',S)
        self.assertIn('usageState.accept(serial,at,v)) evaluate()',usage) # worker cannot request another read
        self.assertIn('usageSignal: Boolean = false',S)
        self.assertIn('now.toLocalDate().atStartOfDay(now.zone).toInstant().toEpochMilli()',S)
        self.assertLess(usage.index('UsageReader.usedTodayMs(this,pkg)'), usage.index('val at = SystemClock.elapsedRealtime()'))
        paused=S[S.index('if (paused > 0) {'):S.index('val focusScoped = all.any')]
        self.assertIn('invalidateUsage()', paused)
        forgot=S[S.index('private fun forget()'):S.index('private data class WindowProof')]
        self.assertIn('invalidateUsage()', forgot)
    def test_record_reset_generation_before_enqueue(self):
        g=S.index('val recordGeneration = store.interventionGeneration()')
        self.assertLess(g,S.index('worker.execute { runCatching { store.recordIntervention(pkg,rule.mode,recordGeneration) } }'))
if __name__ == '__main__': unittest.main()
