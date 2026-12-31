"""Packaged PCM and static wiring tests; not an Android playback/focus runtime claim."""
import math
import re
import struct
import unittest
import wave
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "app/src/main/java/com/shaanguard/studyfocus"
ROOM = (SRC / "FocusAudio.kt").read_text()
FOCUS = (SRC / "FocusPages.kt").read_text()
CONTROLS = FOCUS.split("private fun addAmbience(", 1)[1].split("private fun addPlanner(", 1)[0]


class FocusAudio(unittest.TestCase):
    def test_pcm_real_distinct_distortion_safe_loopable_ambience(self):
        pcm = {}
        for name, seconds in (("quiet_rain", 8), ("pink_noise", 16), ("brown_noise", 16)):
            with wave.open(str(ROOT / f"app/src/main/res/raw/{name}.wav"), "rb") as f:
                self.assertEqual((f.getnchannels(), f.getsampwidth(), f.getframerate(), f.getnframes()),
                                 (1, 2, 16000, 16000 * seconds))
                samples = struct.unpack("<" + str(f.getnframes()) + "h", f.readframes(f.getnframes()))
            rms = math.sqrt(sum(n * n for n in samples) / len(samples))
            peak = max(abs(n) for n in samples)
            self.assertGreater(rms, 1200)
            self.assertLess(rms, 2800)
            self.assertLess(abs(sum(samples) / len(samples)), 25) # no DC shift
            self.assertLess(peak, int(32767*.35))
            seam = abs(samples[-1] - samples[0])
            self.assertLess(seam, int(.09 * 32767))
            if name != "quiet_rain":
                self.assertEqual(seam, 0) # explicit click-safe asset join
            pcm[name] = samples
            self.assertNotEqual(samples[:8000], samples[8000:16000]) # nontrivial audio
            print(f"{name}: {seconds}s, RMS {20 * math.log10(rms/32767):.2f}dBFS, peak {20 * math.log10(peak/32767):.2f}dBFS, join delta {seam}")
        self.assertNotEqual(pcm["pink_noise"], pcm["brown_noise"])
        # Relative first-difference energy is a lightweight signal spectrum proxy:
        # brown bed must be notably smoother (lower high-frequency energy) than pink.
        def relative_diff(samples):
            return sum((samples[i]-samples[i-1])**2 for i in range(1,len(samples))) / sum(n*n for n in samples)
        self.assertLess(relative_diff(pcm["brown_noise"]), .5 * relative_diff(pcm["pink_noise"]))

    def test_no_autoplay_no_background_recording_or_network(self):
        self.assertEqual(CONTROLS.count("sound.play("), 1)
        self.assertRegex(CONTROLS, r"play\.setOnClickListener\{if\(sound\.phase==FocusAudioGate\.Phase\.IDLE\)sound\.play\(assets\[selected\]\)")
        self.assertIn("selected=i;sound.stop()", CONTROLS)
        self.assertIn("gate.begin(room.available())", ROOM)
        for token in ("MediaRecorder", "AudioRecord", "WakeLock", "startForeground", "startService(", "http://", "https://", "postDelayed(", "Thread("):
            self.assertNotIn(token, ROOM + CONTROLS)
        self.assertIn("setWillPauseWhenDucked(true)", ROOM)
        self.assertIn("if(change<0&&gate.current(ticket))stop()", ROOM)
        self.assertIn("gate.ready(ticket,room.available())", ROOM)
        self.assertIn("gate.current(ticket)&&player===ready", ROOM)
        self.assertLess(ROOM.index("gate.stop()"), ROOM.index("old?.release()"))
        self.assertIn("abandonAudioFocusRequest", ROOM)

    def test_hide_pause_stop_detach_no_resume_and_local_volume(self):
        for token in ("onActivityPaused(a:Activity){if(a===activity)onHidden?.invoke()}",
                      "onActivityStopped(a:Activity){if(a===activity)onHidden?.invoke()}",
                      "onActivityDestroyed(a:Activity){if(a===activity)onHidden?.invoke()}",
                      "onActivityResumed(a:Activity){}", "if(!isVisible)onHidden?.invoke()",
                      "if(!hasWindowFocus)onHidden?.invoke()", "room.onHidden={stop();afterHidden()}",
                      "unregisterActivityLifecycleCallbacks(lifecycle)"):
            self.assertIn(token, ROOM)
        d = ROOM.split("override fun onDetachedFromWindow()", 1)[1].split("internal class FocusAudioPlayer", 1)[0]
        self.assertIn("onHidden?.invoke()", d)
        self.assertIn("fun acceptsVolume(bar:SeekBar)=room.available()&&bar.isAttachedToWindow&&bar.isShown", CONTROLS)
        self.assertIn("if(fromUser&&!acceptsVolume(bar))return", CONTROLS)
        self.assertIn("if(fromUser)saveVolume(volumeDraft.change(value))", CONTROLS)
        self.assertIn("if(acceptsVolume(bar))volumeDraft.beginTouch()", CONTROLS)
        self.assertIn("if(!opening)saveVolume(volumeDraft.finishTouch())", CONTROLS)
        self.assertIn("saveVolume(volumeDraft.finishTouch(bar.progress.takeIf{acceptsVolume(bar)}))", CONTROLS)
        self.assertIn("activity.focusAudioResumed()&&isAttachedToWindow", ROOM)
        activity=(SRC / "MainActivity.kt").read_text()
        self.assertIn("internal fun focusAudioResumed():Boolean=resumed",activity)
        self.assertIn("resumed=true", activity.split("override fun onResume()",1)[1].split("override fun onPause()",1)[0])
        self.assertIn("resumed=false", activity.split("override fun onPause()",1)[1].split("override fun onWindowFocusChanged",1)[0])
        self.assertIn("FocusAudioPlayer(room,::update,{saveVolume(volumeDraft.finishTouch())})", CONTROLS)
        self.assertIn('if(changed!=null)prefs.edit().putInt("focus_sound_volume",changed).apply()', CONTROLS)
        self.assertEqual(CONTROLS.count('putInt("focus_sound_volume",'),1)
        self.assertIn('contentDescription="Focus sound volume"', CONTROLS)


    def test_strict_reflection_during_work_has_immediate_exit_and_no_auto_stop(self):
        dialog = FOCUS.split("private fun confirmStop(", 1)[1].split("private fun history(", 1)[0]
        self.assertIn("prefs.getBoolean(StrictFocus.PREF,false)", dialog)
        self.assertIn("!current.paused && !current.phase.rest", dialog)
        self.assertIn('prefs.getBoolean("reflect",false)||strictWork', dialog)
        self.assertIn('"Keep going",action,immediate,closed={timer?.cancel()}', dialog)
        self.assertIn('val immediate=if(reflect){if(pausing)"Pause now" else "Save now"}else null', dialog)
        self.assertIn('if(pausing)"Pause now" else "Save now"', dialog)
        self.assertIn("proceed.text=action;proceed.isEnabled=true", dialog)
        self.assertIn("closed={timer?.cancel()}", dialog)

    def test_timer_actions_are_scoped_to_original_visible_session(self):
        boundary = FOCUS.split("private fun timerIntent(", 1)[1].split("private fun history(", 1)[0]
        self.assertIn("FocusTimerIntent.matchesId(id,sequence,current.id,current.sequence)", boundary)
        self.assertIn("timerIntent(a,id,sequence)?:return", boundary)
        self.assertIn("fun safeCommit(){if(timerIntent(a,id,sequence)!=null)commit()}", boundary)
        self.assertIn("a.confirmForegroundChoice(", boundary)
        self.assertIn("closed={timer?.cancel()}){safeCommit()}?:return", boundary)
        self.assertIn("if(pausing&&!reflect){safeCommit();return}", boundary)
        for call in ("confirmStop(a,true,snap.id,snap.sequence)",
                     "confirmStop(a,false,snap.id,snap.sequence)",
                     "SessionStore.pauseIfCurrent(a,snap.id,snap.sequence)",
                     "SessionStore.resumeIfCurrent(a,snap.id,snap.sequence)",
                     "SessionStore.endIfCurrent(a,snap.id,snap.sequence)",
                     "receipt(a,snap.id)"):
            self.assertIn(call, FOCUS)
        ledger = (SRC / "SessionStore.kt").read_text()
        for operation in ("pauseIfCurrent", "resumeIfCurrent", "endIfCurrent"):
            method = ledger.split("@Synchronized fun " + operation + "(",1)[1].split("\n    }",1)[0]
            self.assertIn("current(c,id,sequence)?:return false",method)
        self.assertIn("it.id==id&&it.sequence==sequence",ledger)
        self.assertIn("importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO", CONTROLS)

if __name__ == "__main__":
    unittest.main()
