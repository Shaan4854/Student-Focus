import android.app.*;import android.content.*;import android.content.pm.*;import android.graphics.Rect;import android.os.*;import android.view.*;import android.view.accessibility.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.android.controller.*;import org.robolectric.annotation.*;import org.robolectric.shadows.*;
import static org.junit.Assert.*;import static org.robolectric.Shadows.shadowOf;import java.lang.reflect.*;import java.util.*;import java.util.concurrent.*;
/** Real public service-event and interrupt entry, rule load, window proof, native SQLite.
 * Authored foreground package and window; WM add acceptance and first attach are deliberately separable.
 * Attached views are added to a real test Activity view tree, not a physical system overlay. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class GuardPendingQA {
 static final String P="org.example.focusfixture"; ActivityController<Activity> act; ServiceController<GuardService> svc; FrameLayout host;
 GuardService g; FocusStore store; WindowManager real; View requested; int adds; boolean attachOnAdd; long delay=-1; int edge=360;
 void idle(){shadowOf(Looper.getMainLooper()).idle();}
 void flush()throws Exception{Field f=GuardService.class.getDeclaredField("worker");f.setAccessible(true);((ExecutorService)f.get(g)).submit(()->{}).get(8,TimeUnit.SECONDS);}
 int count()throws Exception{flush();return store.interventionCountToday();}
 void attach(View v){host.addView(v,new FrameLayout.LayoutParams(320,500));assertTrue(v.isAttachedToWindow());}
 void supplyCurrentWindow(){AccessibilityWindowInfo w=AccessibilityWindowInfo.obtain();ShadowAccessibilityWindowInfo sw=shadowOf(w);sw.setId(46);sw.setType(AccessibilityWindowInfo.TYPE_APPLICATION);sw.setActive(true);sw.setFocused(true);sw.setBoundsInScreen(new Rect(0,0,edge,620));AccessibilityNodeInfo n=AccessibilityNodeInfo.obtain();n.setPackageName(P);n.setVisibleToUser(true);n.setBoundsInScreen(new Rect(0,0,edge,620));shadowOf(n).setAccessibilityWindowInfo(w);sw.setRoot(n);
 ((ShadowAccessibilityService)shadowOf(g)).setWindows(Collections.singletonList(w));}
 void event(){supplyCurrentWindow();AccessibilityEvent e=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);e.setPackageName(P);g.onAccessibilityEvent(e);}
 void first(){event();assertTrue("public event did not request an overlay: "+GuardDiagnosticProbe.INSTANCE.getLatest(),adds==1);assertNotNull(requested);}
 @Before public void setup()throws Exception{
 act=Robolectric.buildActivity(Activity.class).setup().visible();host=new FrameLayout(act.get());act.get().setContentView(host);idle();assertTrue(host.isAttachedToWindow());svc=Robolectric.buildService(GuardService.class).create();g=svc.get();store=FocusStore.Companion.get(g);assertEquals(System.getProperty("timer.qa.locale").substring(0,2),g.getResources().getConfiguration().getLocales().get(0).getLanguage());
 PackageInfo pi=new PackageInfo();pi.packageName=P;pi.applicationInfo=new ApplicationInfo();pi.applicationInfo.packageName=P;pi.applicationInfo.enabled=true;pi.applicationInfo.uid=14003;shadowOf(g.getPackageManager()).installPackage(pi);
 store.getPrefs().edit().putLong("pause_until_wall",0L).putBoolean("consented",true).putBoolean("protection_enabled",true).commit();store.clearRules();store.clearInterventions();store.saveRule(new com.shaanguard.studyfocus.Rule(0,P,"Demo","BLOCK",30,10,0,0,127,true,false,""));
 shadowOf(g.getSystemService(PowerManager.class)).setIsInteractive(true);real=g.getSystemService(WindowManager.class);
 WindowManager controlled=(WindowManager)Proxy.newProxyInstance(WindowManager.class.getClassLoader(),new Class[]{WindowManager.class},(obj,m,a)->{switch(m.getName()){
 case "addView":requested=(View)a[0];adds++;if(attachOnAdd)attach(requested);
 if(delay>=0){View scheduled=requested;new Handler(Looper.getMainLooper()).postDelayed(()->{if(requested==scheduled && scheduled.getVisibility()==View.VISIBLE && !scheduled.isAttachedToWindow())attach(scheduled);},delay);}return null;
 case "removeView":case "removeViewImmediate":View old=(View)a[0];if(old.getParent()==host)host.removeView(old);return null;
 case "updateViewLayout":return null;
 default:try{return m.invoke(real,a);}catch(InvocationTargetException ex){throw ex.getCause();}}});
 Field f=GuardService.class.getDeclaredField("wm$delegate");f.setAccessible(true);f.set(g,kotlin.LazyKt.lazyOf(controlled));Method c=GuardService.class.getDeclaredMethod("onServiceConnected");c.setAccessible(true);c.invoke(g);flush();idle();GuardDiagnosticProbe.INSTANCE.begin();
 }
 @After public void end(){if(svc!=null)svc.destroy();if(act!=null)act.pause().stop().destroy();}
 View frameworkRequest()throws Exception{
  Field f=GuardService.class.getDeclaredField("wm$delegate");f.setAccessible(true);f.set(g,kotlin.LazyKt.lazyOf(real));
  event();Field vf=GuardService.class.getDeclaredField("view");vf.setAccessible(true);View v=(View)vf.get(g);
  assertNotNull(v);assertFalse("first traversal is pending",v.isAttachedToWindow());assertEquals(GuardProbeReason.OVERLAY_PENDING,GuardDiagnosticProbe.INSTANCE.getLatest());return v;
 }

 View owned()throws Exception{Field f=GuardService.class.getDeclaredField("view");f.setAccessible(true);return (View)f.get(g);}
 Button pauseButton(View v){if(v instanceof Button && "Pause all protection for 5 min".contentEquals(((Button)v).getText()))return (Button)v;if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){Button child=pauseButton(group.getChildAt(i));if(child!=null)return child;}}return null;}
 void advance(int ms){shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms));}
 void windowListEvent(){AccessibilityEvent e=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOWS_CHANGED);g.onAccessibilityEvent(e);}
 @Test public void actualWmWindowStateThenWindowsChangedKeepsFirstPanel()throws Exception{View v=frameworkRequest();supplyCurrentWindow();windowListEvent();idle();
 assertTrue("the accepted panel must reach its first traversal",v.isAttachedToWindow());assertSame(v,owned());assertEquals(1,count());}
 @Test public void actualWmIdenticalEntryBeforeTraversalKeepsPanel()throws Exception{View v=frameworkRequest();event();event();idle();
 assertTrue(v.isAttachedToWindow());assertSame(v,owned());assertEquals(1,count());}
 @Test public void actualWmInterruptBeforeTraversalWinsEvenAfterDuplicate()throws Exception{View v=frameworkRequest();event();g.onInterrupt();idle();assertNull(owned());assertFalse(v.isAttachedToWindow());assertEquals(0,count());}
 @Test public void slowFirstDrawDuringEntryBurstHasVisibleRecoveryControls()throws Exception{
 delay=32;first();View initial=requested;for(int i=0;i<10;i++){advance(10);event();}
 View panel=owned();assertNotNull(panel);System.out.println("BURST at 100ms: adds="+adds+" attached="+panel.isAttachedToWindow()+" insights="+count());assertTrue("no interruption or recovery control displayed within the fixture visit",panel.isAttachedToWindow());assertSame(initial,panel);assertEquals(1,adds);assertEquals(View.VISIBLE,panel.getVisibility());assertEquals(1,count());
 Button pause=pauseButton(panel);assertNotNull(pause);assertTrue(pause.isShown());assertTrue(pause.performClick());idle();assertNull(owned());assertTrue(store.getPrefs().getLong("pause_until_wall",0L)>0);event();assertNull(owned());
 }
 @Test public void extremelyDelayedRequestCanRetryAfterBound()throws Exception{first();View old=requested;advance(245);event();assertEquals(2,adds);assertNotSame(old,requested);attach(requested);assertEquals(1,count());}
 @Test public void noNewEvidenceNeverSchedulesBackgroundRetry()throws Exception{first();advance(700);assertEquals(1,adds);assertFalse(requested.isAttachedToWindow());assertEquals(0,count());}
 @Test public void changedProvenBoundsReplacePending()throws Exception{first();View old=requested;edge=300;event();assertEquals(2,adds);assertNotSame(old,requested);attach(old);assertEquals(0,count());attach(requested);assertEquals(1,count());}
 @Test public void lostFocusBeforeFirstTraversalRemovesRequest()throws Exception{first();View old=requested;
 ((ShadowAccessibilityService)shadowOf(g)).setWindows(Collections.emptyList());windowListEvent();assertNull(owned());attach(old);assertEquals(0,count());}
 @Test public void detachedPreviouslyVisiblePanelIsNotAFirstPendingDraw()throws Exception{first();View old=requested;attach(old);host.removeView(old);event();assertEquals(2,adds);assertNotSame(old,requested);attach(requested);assertEquals(2,count());}
 @Test public void voluntaryOptOutDuringBurstKeepsRecoveryOpen()throws Exception{delay=32;first();advance(10);event();store.getPrefs().edit().putBoolean("protection_enabled",false).commit();idle();advance(50);assertNull(owned());assertEquals(0,count());}
 @Test public void interruptedBurstIsNeverCountedOnALateDelivery()throws Exception{delay=32;first();advance(10);event();g.onInterrupt();advance(70);assertNull(owned());assertEquals(0,count());}
}
