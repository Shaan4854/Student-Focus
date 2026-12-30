import static org.junit.Assert.*;
import android.content.Context;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import com.shaanguard.studyfocus.Rule;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "en-rUS-w360dp-h640dp-port-mdpi", shadows={WindowReturnQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class FocusRuleJourney {
  final WindowReturnQA f=new WindowReturnQA();
  ActivityController<MainActivity> ac; MainActivity a;
  final String target=WindowReturnQA.APP, other=WindowReturnQA.OTHER, whole=WindowReturnQA.WHOLE;
  static final WindowReturnQA.Page page=WindowReturnQA.Page.NO_BAR;
  long origin; String sessionId;
  @Before public void init() throws Exception {
    f.setup();f.install(other,14402);f.store.clearRules();
    // Isolate the in-process timer ledger between fixture methods, never user data.
    SessionStore.INSTANCE.clearAll(f.svc);assertTrue(SessionStore.INSTANCE.entries(f.svc,10,0).isEmpty());
    f.store.saveRule(new Rule(0,target,"Fixture","BLOCK",30,10,0,0,127,true,true,""));
    f.store.getPrefs().edit().putString("draft_subject","Optics").putString("draft_mode","Pomodoro")
      .putInt("draft_work",1).putInt("draft_rest",1).putInt("draft_rounds",2).commit();
    ac=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ac.get();settle();
  }
  @After public void done(){try{if(ac!=null)ac.pause().stop().destroy();}finally{f.end();}}
  void settle()throws Exception {f.idle(); f.flush();f.flush();}
  void enter(String pkg)throws Exception {f.entry(pkg,page);settle();}
  void press(String label)throws Exception {
    View v=f.find(a.getWindow().getDecorView(),label);assertNotNull("timer control "+label,v);
    while(!v.isClickable())v=(View)v.getParent();assertTrue(v.isEnabled());assertTrue(v.performClick());settle();
  }
  void start()throws Exception {press("Start session"); FocusSnapshot s=SessionStore.INSTANCE.snapshot(a);
    sessionId=s.getId();assertEquals("Optics",s.getSubject());assertEquals(2,s.getRounds());origin=SystemClock.elapsedRealtime()-s.getElapsed();}
  void at(long elapsed)throws Exception {long delta=origin+elapsed-SystemClock.elapsedRealtime();assertTrue("past target",delta>=0);f.advance(delta);settle();}
  @Test public void passiveWorkBreakWorkFinishWithoutAnotherAppEvent()throws Exception{
    start();enter(target);View first=f.shown(whole);f.count(1);
    at(59999);assertSame(first,f.shown(whole));
    at(60000);f.detached(first);at(119999);f.absent();at(120000);View second=f.shown(whole);f.count(2);
    at(180000);f.detached(second);f.count(2);
    assertNull(SessionStore.INSTANCE.snapshot(a)); java.util.List<FocusEntry> entries=SessionStore.INSTANCE.entries(a,50,0);
    assertEquals("only one archived row",1,entries.size());
    assertEquals("same session appears exactly once",1,entries.stream().filter(e->e.getId().equals(sessionId)).count());
    FocusEntry row=SessionStore.INSTANCE.entryById(a,sessionId); assertEquals(120000,row.getStudy()); assertEquals("Completed",row.getResult());
  }
  @Test public void noLiveSessionAndPausedWorkStayOpenUntilResume()throws Exception{
    enter(target);f.absent();enter(other);start();enter(target);f.shown(whole);
    enter(other);f.absent();press("Pause session");enter(target);f.absent();f.advance(70000);f.absent();
    enter(other);press("Resume session");enter(target);f.shown(whole);f.count(2);
  }
  @Test public void ordinaryRuleStillOperatesWhenScopedRuleIsInRest()throws Exception{
    f.store.saveRule(new Rule(0,other,"Neutral","BLOCK",30,10,0,0,127,true,false,""));settle();
    start();enter(target);f.shown(whole);at(60000);f.absent();
    enter(other);f.shown("Neutral is on your focus list. You are always in control.");
    f.tap(WindowReturnQA.HOME);enter(target);f.absent();
  }
  @Test public void voluntaryGlobalPauseSurvivesNextWorkRound()throws Exception{
    start();enter(target);f.shown(whole);f.tap(WindowReturnQA.PAUSE);
    at(120000);enter(target);f.absent();assertTrue(SessionStore.INSTANCE.active(a));f.count(1);
  }
  @Test public void staleForegroundAtWorkReentryDoesNotCoverAnUnrelatedApp()throws Exception{
    start();enter(target);f.shown(whole);at(60000);f.absent();
    WindowReturnQA.state(other,WindowReturnQA.Shape.FULL,page);
    at(120000);f.absent();f.count(1);enter(target);f.shown(whole);f.count(2);
  }
}
