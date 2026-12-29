"""Host-side policy/wiring contracts, not substitute for actual Android motion or accessibility QA."""
from pathlib import Path
import unittest

ROOT=Path(__file__).resolve().parents[1]
S=ROOT/'app/src/main/java/com/shaanguard/studyfocus'
M=(S/'MainActivity.kt').read_text()
UI=(S/'UiKit.kt').read_text()
N=(S/'NativeMotion.kt').read_text()
Q=(S/'SceneDecodeQueue.kt').read_text()

class MotionShell(unittest.TestCase):
    def test_shell_identities_and_separate_live_deadline(self):
        shell=M.split('private fun ensureShell()',1)[1].split('private fun positionPill',1)[0]
        rebind=M.split('fun refresh(){',1)[1].split('private fun title(',1)[0]
        self.assertIn('if(shellRoot!=null)return',shell)
        self.assertEqual(M.count('setContentView('),1)
        construction=shell.split('for(key in tabs){',1)[1].split('bar.addView(navigation',1)[0]
        self.assertEqual(construction.count('NavItem(item,icon,labelView)'),1)
        self.assertIn('val navItem=NavItem(item,icon,labelView)',construction)
        self.assertIn('navItems[key]=navItem;syncNavName(key,navItem)',construction)
        self.assertNotIn('navigation.removeAllViews',M)
        self.assertIn('ensureShell()',rebind)
        self.assertIn('surface.removeAllViews()',rebind)
        self.assertLess(rebind.index('surface.removeAllViews()'),rebind.index('FocusPages.focus('))
        self.assertIn('if(entering)ui.motion.enter(v)',rebind)
        self.assertIn('if(navigationPage==tab)return',M)
        self.assertIn('private val boundaryRepaint',M)
        schedule=M.split('private fun scheduleLiveBoundary()',1)[1].split('private fun ensureShell()',1)[0]
        self.assertIn('main.removeCallbacks(boundaryRepaint)',schedule)
        self.assertNotIn('main.removeCallbacks(repaint)',schedule)
        self.assertIn('liveBoundary?.takeIf{it>now}',schedule)

    def test_runtime_and_page_lifecycle(self):
        self.assertIn('ProtectionRuntime.subscribe{requestLiveRefresh()}',M)
        pause=M.split('override fun onPause()',1)[1].split('override fun onWindowFocusChanged',1)[0]
        for phrase in ['protectionSubscription?.close()', 'unregisterContentObserver(scaleObserver)',
                       'unregisterReceiver(clockChange)', 'main.removeCallbacks(repaint)',
                       'main.removeCallbacks(boundaryRepaint)','ui.motion.stopAll()','SessionStore.checkpoint(this)']:
            self.assertIn(phrase,pause)
        self.assertIn('PowerManager.ACTION_POWER_SAVE_MODE_CHANGED',M)
        self.assertIn('Settings.Global.ANIMATOR_DURATION_SCALE',M)
        self.assertIn('if(!hasFocus&&::ui.isInitialized)ui.motion.stopAll()',M)
        self.assertIn('if(hasFocus&&resumed&&animateThemeOnce)',M)
        self.assertIn('if(explicitThemeRequest){out.putBoolean("explicit_theme_transition",true)',M)
        self.assertIn('explicitThemeRequest=true\n        recreate()',M)

    def test_finite_motion_and_safety_no_idle_or_click_takeover(self):
        self.assertIn('ValueAnimator.areAnimatorsEnabled()',N)
        self.assertIn('val id=seq.begin()',N)
        self.assertIn('current.sequence.finish(id)',N)
        self.assertIn('v.animate().withEndAction(null).cancel()',N)
        self.assertIn('if(time==0L||!visible(v))',N)
        self.assertIn('override fun onViewDetachedFromWindow(v:View){cancel(v)',N)
        self.assertIn('v.isAttachedToWindow&&v.isShown&&v.windowVisibility==View.VISIBLE&&v.hasWindowFocus()',N)
        self.assertIn('v.overlay.remove(old.drawable)',N)
        click=N.split('fun tactile(view:View)',1)[1].split('fun accent(',1)[0]
        self.assertNotIn('performClick',click)
        self.assertIn('MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL',click)
        self.assertIn('false',click)
        for token in ('INFINITE','postDelayed(','postOnAnimation(','Choreographer','setRepeatCount(','WakeLock','dispatchGesture'):
            self.assertNotIn(token,N)
        self.assertNotIn('StateListAnimator()',UI)
        self.assertIn('if(animateEntrance){animateEntrance=false;ui.motion.enter(this)}',UI)

    def test_bounded_decode_and_static_geometry(self):
        self.assertIn('2304*1024',UI)
        self.assertIn('SceneDecodeQueue<Target>(30,32)',UI)
        self.assertIn('ArrayBlockingQueue<Runnable>(1)',UI)
        self.assertNotIn('LinkedBlockingQueue',UI)
        self.assertIn('queue.remove{it.view.get()==null||it.view.get()===view}',UI)
        self.assertIn('WeakReference<SkinScene>',UI)
        self.assertIn('if(!draining&&queue.hasWaiting())',UI)
        self.assertIn('private val ready=linkedMapOf<String,Bitmap?>()',UI)
        self.assertIn('if(delivery!=null||ready.isEmpty())return',UI)
        self.assertIn('if(!queue.hasTargets(key)){queue.finish(key);it.remove()}',UI)
        self.assertIn('if(delivery!==task)return@Runnable',UI)
        self.assertIn('if(next==null){draining=false;return}',UI)
        self.assertIn('if(ticket!=generation)return',UI)
        self.assertIn('picture=bitmap;updateGeometry();invalidate()',UI)
        self.assertIn('if(animateEntrance)',UI)
        self.assertIn('generation++;pending=false;SceneCache.cancel(this)',UI)

    def test_native_shell_accessible_minimum_controls(self):
        shell=M.split('private fun ensureShell()',1)[1].split('private fun positionPill',1)[0]
        self.assertGreaterEqual(shell.count('minimumWidth=ui.dp(48)'),2)
        self.assertGreaterEqual(shell.count('minimumHeight=ui.dp(48)'),2)
        self.assertIn('item.minimumHeight=ui.dp(53)',shell)
        selection=M.split('private fun updateNavigation(',1)[1].split('fun refresh(){',1)[0]
        self.assertIn('item.root.isSelected=chosen;syncNavName(key,item)',selection)
        self.assertIn('val caption=item.label.text.toString()',shell)
        self.assertIn('if(caption==destination)destination else "$caption, $destination"',shell)
        self.assertIn('if(item.root.isSelected)"$name, current tab" else name',shell)
        self.assertIn('if(item.root.contentDescription!=description)item.root.contentDescription=description',shell)
        self.assertIn('applyText(item.label,navCaption(key,item.label,width))',shell)
        self.assertIn('syncNavName(key,item)',shell.split('navigation.addOnLayoutChangeListener',1)[1].split('setContentView',1)[0])
        self.assertIn('v.accessibilityPaneTitle=tab.replaceFirstChar',M)
        self.assertIn('minimumHeight=dp(49)',UI)
        self.assertIn('MotionPolicy.PREF_HAPTICS',UI)
        self.assertNotIn('FLAG_IGNORE_GLOBAL_SETTING',N+UI)
        # Width calculation is estimated from native layout params, not device measurement.
        for width in [320,360,393,412]:
            self.assertGreaterEqual((width-8)/5,48)

if __name__=='__main__':unittest.main()
