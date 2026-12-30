import android.app.*;import android.content.*;import android.content.pm.*;import android.graphics.Rect;import android.os.*;import android.view.*;import android.view.accessibility.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.android.controller.*;import org.robolectric.annotation.*;import org.robolectric.shadows.*;
import static org.junit.Assert.*;import static org.robolectric.Shadows.shadowOf;import java.lang.reflect.*;import java.util.*;import java.util.concurrent.*;
/** Real public service-event and interrupt entry, rule load, window proof, native SQLite.
 * Authored foreground package and window; WM add acceptance and first attach are deliberately separable.
 * Attached views are added to a real test Activity view tree, not a physical system overlay. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class GuardInterventionQA {
 static final String P="org.example.focusfixture"; ActivityController<Activity> act; ServiceController<GuardService> svc; FrameLayout host;
 GuardService g; FocusStore store; WindowManager real; View requested; int adds; boolean attachOnAdd;
 void idle(){shadowOf(Looper.getMainLooper()).idle();}
 void flush()throws Exception{Field f=GuardService.class.getDeclaredField("worker");f.setAccessible(true);((ExecutorService)f.get(g)).submit(()->{}).get(8,TimeUnit.SECONDS);}
 int count()throws Exception{flush();return store.interventionCountToday();}
 void attach(View v){host.addView(v,new FrameLayout.LayoutParams(320,500));assertTrue(v.isAttachedToWindow());}
 void event(){AccessibilityWindowInfo w=AccessibilityWindowInfo.obtain();ShadowAccessibilityWindowInfo sw=shadowOf(w);sw.setId(46);sw.setType(AccessibilityWindowInfo.TYPE_APPLICATION);sw.setActive(true);sw.setFocused(true);sw.setBoundsInScreen(new Rect(0,0,360,620));AccessibilityNodeInfo n=AccessibilityNodeInfo.obtain();n.setPackageName(P);n.setVisibleToUser(true);n.setBoundsInScreen(new Rect(0,0,360,620));shadowOf(n).setAccessibilityWindowInfo(w);sw.setRoot(n);
 ((ShadowAccessibilityService)shadowOf(g)).setWindows(Collections.singletonList(w));AccessibilityEvent e=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);e.setPackageName(P);g.onAccessibilityEvent(e);}
 void first(){event();assertTrue("public event did not request an overlay: "+GuardDiagnosticProbe.INSTANCE.getLatest(),adds==1);assertNotNull(requested);}
 @Before public void setup()throws Exception{
 act=Robolectric.buildActivity(Activity.class).setup().visible();host=new FrameLayout(act.get());act.get().setContentView(host);idle();assertTrue(host.isAttachedToWindow());svc=Robolectric.buildService(GuardService.class).create();g=svc.get();store=FocusStore.Companion.get(g);assertEquals(System.getProperty("timer.qa.locale").substring(0,2),g.getResources().getConfiguration().getLocales().get(0).getLanguage());
 PackageInfo pi=new PackageInfo();pi.packageName=P;pi.applicationInfo=new ApplicationInfo();pi.applicationInfo.packageName=P;pi.applicationInfo.enabled=true;pi.applicationInfo.uid=14003;shadowOf(g.getPackageManager()).installPackage(pi);
 store.getPrefs().edit().putBoolean("consented",true).putBoolean("protection_enabled",true).commit();store.clearRules();store.clearInterventions();store.saveRule(new com.shaanguard.studyfocus.Rule(0,P,"Demo","BLOCK",30,10,0,0,127,true,false,""));
 shadowOf(g.getSystemService(PowerManager.class)).setIsInteractive(true);real=g.getSystemService(WindowManager.class);
 WindowManager controlled=(WindowManager)Proxy.newProxyInstance(WindowManager.class.getClassLoader(),new Class[]{WindowManager.class},(obj,m,a)->{switch(m.getName()){
 case "addView":requested=(View)a[0];adds++;if(attachOnAdd)attach(requested);return null;
 case "removeView":case "removeViewImmediate":View old=(View)a[0];if(old.getParent()==host)host.removeView(old);return null;
 case "updateViewLayout":return null;
 default:try{return m.invoke(real,a);}catch(InvocationTargetException ex){throw ex.getCause();}}});
 Field f=GuardService.class.getDeclaredField("wm$delegate");f.setAccessible(true);f.set(g,kotlin.LazyKt.lazyOf(controlled));Method c=GuardService.class.getDeclaredMethod("onServiceConnected");c.setAccessible(true);c.invoke(g);flush();idle();GuardDiagnosticProbe.INSTANCE.begin();
 }
 @After public void end(){if(svc!=null)svc.destroy();if(act!=null)act.pause().stop().destroy();}
 @Test public void pendingRequestIsNotAnInterruption()throws Exception{first();assertFalse(requested.isAttachedToWindow());assertEquals(0,count());}
 @Test public void interruptBeforeFirstAttachDoesNotCount()throws Exception{first();g.onInterrupt();assertEquals(0,count());}
 @Test public void lateAttachOfCancelledPanelDoesNotCount()throws Exception{first();View old=requested;g.onInterrupt();attach(old);assertEquals(0,count());}
 @Test public void delayedAttachRecordsOnce()throws Exception{first();attach(requested);assertEquals(1,count());event();assertEquals(1,adds);assertEquals(1,count());}
 @Test public void immediateAttachRecordsOnce()throws Exception{attachOnAdd=true;first();assertEquals(1,count());event();assertEquals(1,adds);assertEquals(1,count());}
 @Test public void clearBeforeAttachCannotReviveCounter()throws Exception{first();flush();store.clearInterventions();attach(requested);assertEquals(0,count());}
 @Test public void supersededRequestCountsOnlyAttachedReplacement()throws Exception{first();View old=requested;shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(245));event();assertEquals(2,adds);assertNotSame(old,requested);attach(old);attach(requested);assertEquals(1,count());}
 @Test public void freshVisitAfterDismissCountsSeparately()throws Exception{attachOnAdd=true;first();g.onInterrupt();event();assertEquals(2,adds);assertEquals(2,count());}
 @Test public void detachAndReattachSamePanelDoesNotCountTwice()throws Exception{first();attach(requested);host.removeView(requested);attach(requested);assertEquals(1,count());}
 @Test public void revokeDuringPendingDoesNotRecord()throws Exception{first();flush();store.getPrefs().edit().putBoolean("protection_enabled",false).commit();attach(requested);assertEquals(0,count());}

 // These two controls use the unmodified Robolectric framework WindowManager for add,
 // attachment, traversal and removal; no custom overlay delivery or ViewGroup handoff.
 View frameworkRequest()throws Exception{
  Field f=GuardService.class.getDeclaredField("wm$delegate");f.setAccessible(true);f.set(g,kotlin.LazyKt.lazyOf(real));
  event();Field vf=GuardService.class.getDeclaredField("view");vf.setAccessible(true);View v=(View)vf.get(g);
  assertNotNull(v);assertFalse("first traversal is pending",v.isAttachedToWindow());assertEquals(GuardProbeReason.OVERLAY_PENDING,GuardDiagnosticProbe.INSTANCE.getLatest());return v;
 }
 @Test public void frameworkFirstTraversalIsFirstCount()throws Exception{
  View v=frameworkRequest();int before=count();idle();assertTrue(v.isAttachedToWindow());assertEquals(1,count());g.onInterrupt();assertFalse(v.isAttachedToWindow());
  assertEquals("no count before first traversal",0,before);
 }
 @Test public void frameworkImmediateInterruptCancelsUnseenPanel()throws Exception{
  View v=frameworkRequest();g.onInterrupt();idle();assertFalse(v.isAttachedToWindow());assertEquals(0,count());
 }

 View find(View v,String txt){if(v.getVisibility()!=View.VISIBLE)return null;if(v instanceof TextView && txt.contentEquals(((TextView)v).getText()))return v;if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View child=find(group.getChildAt(i),txt);if(child!=null)return child;}}return null;}
 String insights(){ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup().visible();try{
  MainActivity a=c.get();a.navigate("insights");idle();View label=find(a.getWindow().getDecorView(),"Interventions today");assertNotNull(label);ViewGroup tile=(ViewGroup)label.getParent();
  return ((TextView)tile.getChildAt(0)).getText().toString();
 }finally{c.pause().stop().destroy();}}
 @Test public void userSeesOnlyAttachedVisitsInActualInsights()throws Exception{
  frameworkRequest();g.onInterrupt();idle();flush();String before=insights();
  event();idle();flush();String after=insights();assertEquals("after a cancelled request", "0",before);assertEquals("after a fully attached visit", "1",after);
 }
}
