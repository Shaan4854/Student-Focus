import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.*;
import android.content.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import com.shaanguard.studyfocus.Rule;
import java.lang.reflect.Field;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "en-rUS-w360dp-h640dp-port-mdpi", shadows={WindowReturnQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ScreenPowerJourney {
  final WindowReturnQA f=new WindowReturnQA();
  static final String app=WindowReturnQA.APP;
  static final WindowReturnQA.Page pg=WindowReturnQA.Page.NO_BAR;
  ActivityController<MainActivity> ac; MainActivity a; boolean stopped;
  String id; long origin;
  @Before public void begin()throws Exception{
    f.setup();f.store.clearRules();f.store.clearInterventions();
    SessionStore.INSTANCE.clearAll(f.svc); assertNull(SessionStore.INSTANCE.snapshot(f.svc));
    f.store.getPrefs().edit().putString("theme_style","orbit").putString("motion_quality","high")
      .putBoolean("economy",false).putBoolean("focus_minimal",false)
      .putString("draft_subject","Astronomy").putString("draft_mode","Pomodoro")
      .putInt("draft_work",1).putInt("draft_rest",1).putInt("draft_rounds",2).commit();
    f.store.saveRule(new Rule(0,app,"Fixture","BLOCK",30,10,0,0,127,true,true,""));
    shadowOf(f.svc.getSystemService(ActivityManager.class)).setIsLowRamDevice(false);
    power(false); locked(false); settle();
    String lang=System.getProperty("timer.qa.locale").startsWith("hi")?"hi":"en";
    assertEquals(lang,f.svc.getResources().getConfiguration().getLocales().get(0).getLanguage());
    ac=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ac.get();settle();
    press("Start session");a.navigate("focus");settle();
    FocusSnapshot s=SessionStore.INSTANCE.snapshot(a);assertEquals("Astronomy",s.getSubject());id=s.getId();
    origin=SystemClock.elapsedRealtime()-s.getElapsed();
    assertNotNull(f.find(root(),"Pause session"));assertTrue(root().isShown());
  }
  @After public void done(){try{if(ac!=null){if(!stopped)ac.pause().stop();ac.destroy();}}finally{f.end();}}
  void settle()throws Exception{f.idle();f.flush();f.flush();}
  void press(String text)throws Exception{View v=f.find(root(),text);assertNotNull(text,v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.performClick());settle();}
  View root(){return a.getWindow().getDecorView();}
  View bound(String n)throws Exception{Field e=MainActivity.class.getDeclaredField(n);e.setAccessible(true);return (View)e.get(a);}
  void power(boolean on){shadowOf(f.svc.getSystemService(PowerManager.class)).setIsPowerSaveMode(on);}
  void locked(boolean on){shadowOf(f.svc.getSystemService(KeyguardManager.class)).setKeyguardLocked(on);}
  void interactive(boolean on){shadowOf(f.svc.getSystemService(PowerManager.class)).setIsInteractive(on);}
  void broadcast(String action)throws Exception{f.svc.sendBroadcast(new Intent(action));settle();}
  void saver(boolean on)throws Exception{power(on);broadcast(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);}
  void hide()throws Exception{ac.windowFocusChanged(false);root().setVisibility(View.INVISIBLE);ac.pause().stop();stopped=true;settle();assertFalse(root().isShown());}
  void foreground()throws Exception{ac.restart().start().resume();root().setVisibility(View.VISIBLE);ac.visible().windowFocusChanged(true);stopped=false;settle();assertTrue(root().isShown());}
  void at(long elapsed)throws Exception{long d=origin+elapsed-SystemClock.elapsedRealtime();assertTrue("time target "+elapsed,d>=0);f.advance(d);settle();}
  void surfaces(boolean light)throws Exception{
    assertEquals("effective system/selected light policy",light,a.getUi().getEconomy());
    for(String key:new String[]{"shellRoot","displayed"}){
      View v=bound(key);assertTrue(key+" attached/shown",v.isAttachedToWindow()&&v.isShown());
      String cl=v.getBackground().getClass().getSimpleName();
      assertEquals(key+" retained drawing surface",light?"GradientDrawable":"MaterialSurface",cl);
    }
  }
  @Test public void saverEnabledWhileScreenIsOffRebindsBothSurfacesOnReturn()throws Exception{
    surfaces(false);View page=bound("displayed");
    hide();interactive(false);broadcast(Intent.ACTION_SCREEN_OFF);saver(true);at(8000);
    interactive(true);broadcast(Intent.ACTION_SCREEN_ON);foreground();
    surfaces(true);assertSame("do not replace focus controls",page,bound("displayed"));assertEquals(id,SessionStore.INSTANCE.snapshot(a).getId());
  }
  @Test public void saverDisabledWhileHiddenRestoresChosenQualityOnReturn()throws Exception{
    saver(true);surfaces(true);hide();saver(false);at(4000);foreground();surfaces(false);
    assertTrue(f.find(root(),"Pause session").isShown());assertEquals(id,SessionStore.INSTANCE.snapshot(a).getId());
  }
  @Test public void unchangedResumeDoesNotRedrawBackdropsOrReplaceControls()throws Exception{
    surfaces(false);Drawable bg=bound("shellRoot").getBackground();View pause=f.find(root(),"Pause session");
    hide();at(6000);foreground();surfaces(false);
    assertSame(bg,bound("shellRoot").getBackground());assertSame(pause,f.find(root(),"Pause session"));
  }
  @Test public void visibleSaverTogglesPreservePauseActionAndTimer()throws Exception{
    surfaces(false);View page=bound("displayed");saver(true);surfaces(true);at(5000);saver(false);surfaces(false);
    assertSame(page,bound("displayed"));press("Pause session");assertTrue(SessionStore.INSTANCE.snapshot(a).getPaused());
    press("Resume session");assertFalse(SessionStore.INSTANCE.snapshot(a).getPaused());assertEquals(id,SessionStore.INSTANCE.snapshot(a).getId());
  }
  // Robolectric supplies the lifecycle but not a physical compositor visibility signal.
  void dispatchAggregate(View v,boolean visible){
    boolean here=visible&&v.getVisibility()==View.VISIBLE;
    v.onVisibilityAggregated(here);
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int j=0;j<g.getChildCount();j++)dispatchAggregate(g.getChildAt(j),here);}
  }
  void deliverWindowVisibility(boolean visible)throws Exception{
    View decor=root();
    Object info=org.robolectric.util.ReflectionHelpers.getField(decor,"mAttachInfo");assertNotNull(info);
    org.robolectric.util.ReflectionHelpers.setField(info,"mWindowVisibility",visible?View.VISIBLE:View.INVISIBLE);
    if(visible){decor.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(640,View.MeasureSpec.EXACTLY));decor.layout(0,0,360,640);}
    dispatchAggregate(decor,visible);settle();
  }
  @Test public void hiddenClockStopsPaintingAndShowsActualTimeAtWake()throws Exception{
    deliverWindowVisibility(true);at(2950);TextView digits=f.find(root(),"00:58");assertNotNull("awake visible clock advances",digits);
    hide();deliverWindowVisibility(false);interactive(false);broadcast(Intent.ACTION_SCREEN_OFF);String before=digits.getText().toString();at(26100);
    assertFalse(digits.isShown());assertEquals("no invisible ticking",before,digits.getText().toString());
    interactive(true);broadcast(Intent.ACTION_SCREEN_ON);foreground();deliverWindowVisibility(true);at(27950);
    assertNotNull("fresh readout, not the last hidden value",f.find(root(),"00:33"));
    assertEquals(id,SessionStore.INSTANCE.snapshot(a).getId());assertEquals(0,SessionStore.INSTANCE.entries(a,10,0).size());
  }
  @Test public void screenOffClearsGuardAndLockedWakeCannotReattach()throws Exception{
    hide();f.entry(app,pg);View p=f.shown(WindowReturnQA.WHOLE);f.count(1);
    interactive(false);locked(true);broadcast(Intent.ACTION_SCREEN_OFF);f.detached(p);
    saver(true);at(5500);interactive(true);broadcast(Intent.ACTION_SCREEN_ON);f.absent();f.count(1);
    locked(false);broadcast(Intent.ACTION_USER_PRESENT);f.shown(WindowReturnQA.WHOLE);f.count(2);
    f.tap(WindowReturnQA.PAUSE);f.absent();f.count(2);assertEquals(id,SessionStore.INSTANCE.snapshot(f.svc).getId());
  }
  @Test public void sessionExpiresDuringScreenOffWithoutRevivingOldBlockOrDuplicatingHistory()throws Exception{
    hide();f.entry(app,pg);View p=f.shown(WindowReturnQA.WHOLE);
    interactive(false);locked(true);broadcast(Intent.ACTION_SCREEN_OFF);f.detached(p);saver(true);at(181000);
    interactive(true);broadcast(Intent.ACTION_SCREEN_ON);f.absent();locked(false);broadcast(Intent.ACTION_USER_PRESENT);f.absent();
    f.count(1);foreground();assertNull(SessionStore.INSTANCE.snapshot(a));assertEquals(1,SessionStore.INSTANCE.entries(a,10,0).size());
    FocusEntry row=SessionStore.INSTANCE.entryById(a,id);assertEquals(120000,row.getStudy());assertEquals("Completed",row.getResult());
  }
}
