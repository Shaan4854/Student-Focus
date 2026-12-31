import android.app.*;import android.os.*;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import java.time.*;import java.util.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;import org.robolectric.shadows.ShadowAlertDialog;import static org.junit.Assert.*;
/** Real app views, actual production erase actions and native SQLite. Deliberately replay queued UI dispatch; not a handset tap-frequency benchmark. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class DestructiveConsentQA {
 Application app; MainActivity a; ActivityController<MainActivity> ctl; SessionStore s=SessionStore.INSTANCE;FocusStore f;String live,history;
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 @Before public void setup(){
  app=RuntimeEnvironment.getApplication();ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();idle();
  assertEquals(System.getProperty("timer.qa.locale").substring(0,2),a.getResources().getConfiguration().getLocales().get(0).getLanguage());
  f=FocusStore.Companion.get(app);s.clearAll(app);f.clearRules();f.clearInterventions();
  assertTrue(s.plans(app).isEmpty());assertTrue(s.timetable(app).isEmpty());assertTrue(f.rules().isEmpty());assertTrue(s.start(app,"Stopwatch","Recorded",25,5,1));history=s.snapshot(app).getId();s.end(app);
  s.addPlan(app,"Physics",LocalDate.now().plusDays(3),30);s.addBlock(app,"Physics",1,700,25);
  f.saveRule(new com.shaanguard.studyfocus.Rule(0L,"com.example.fixture","Example","BLOCK",30,10,0,0,127,true,false,""));
  f.getPrefs().edit().putString("private_qa","local").commit();
  assertTrue(s.start(app,"Stopwatch","Live",25,5,1));live=s.snapshot(app).getId();
 }
 @After public void cleanup(){try{ctl.pause().stop().destroy();}catch(RuntimeException ignored){}}
 View walk(View v,String label){if(v instanceof TextView&&label.contentEquals(((TextView)v).getText()))return v;
 if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View t=walk(g.getChildAt(i),label);if(t!=null)return t;}}return null;}
 AlertDialog open(boolean reset){a.navigate(reset?"settings":"insights");idle();View v=walk(a.getWindow().getDecorView(),reset?"Reset local data":"Delete saved sessions");
  assertNotNull("real control",v);while(!v.isClickable())v=(View)v.getParent();v.performClick();idle();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d.isShowing());return d;}
 void tap(View v){v.performClick();idle();}
 void kept(boolean hasHistory){assertEquals("history",hasHistory,s.entryById(app,history)!=null);assertNotNull("live",s.snapshot(app));assertEquals(live,s.snapshot(app).getId());assertEquals(1,s.plans(app).size());assertEquals(1,s.timetable(app).size());assertEquals(1,f.rules().size());assertEquals("local",f.getPrefs().getString("private_qa",""));}
 void compete(boolean reset){AlertDialog d=open(reset);View no=d.getButton(-2),yes=d.getButton(-1);Handler h=new Handler(Looper.getMainLooper());h.post(()->no.performClick());h.post(()->yes.performClick());idle();kept(true);}
 @Test public void keepBeforeQueuedHistoryDelete(){compete(false);}
 @Test public void keepBeforeQueuedFullReset(){compete(true);}
 void dismissed(boolean reset){AlertDialog d=open(reset);View yes=d.getButton(-1);d.cancel();idle();tap(yes);kept(true);}
 @Test public void canceledHistoryCannotErase(){dismissed(false);}
 @Test public void canceledResetCannotErase(){dismissed(true);}
 void background(boolean reset){AlertDialog d=open(reset);View yes=d.getButton(-1);ctl.pause().stop();tap(yes);ctl.restart().start().resume().visible();idle();kept(true);}
 @Test public void stoppedHistoryCannotErase(){background(false);}
 @Test public void stoppedResetCannotErase(){background(true);}
 @Test public void acceptedHistoryOnlyClearsFinished(){tap(open(false).getButton(-1));kept(false);}
 @Test public void acceptedResetStillClearsLocalData(){tap(open(true).getButton(-1));assertNull(s.snapshot(app));assertNull(s.entryById(app,history));assertTrue(s.plans(app).isEmpty());assertTrue(s.timetable(app).isEmpty());assertTrue(f.rules().isEmpty());assertFalse(f.getPrefs().contains("private_qa"));}
 @Test public void consumedHistoryCannotEraseNewSession(){AlertDialog d=open(false);View yes=d.getButton(-1);tap(yes);kept(false);s.end(app);assertNotNull(s.entryById(app,live));tap(yes);assertNotNull("newly finished session retained",s.entryById(app,live));}
 @Test public void canceledHistoryDoesNotPreventFreshReset(){AlertDialog old=open(false);tap(old.getButton(-2));kept(true);tap(open(true).getButton(-1));assertNull(s.snapshot(app));assertNull(s.entryById(app,history));assertTrue(f.rules().isEmpty());}
 @Test public void oldResetCannotEraseReplacementAfterRecreation(){AlertDialog old=open(true);View yes=old.getButton(-1);ctl.recreate().windowFocusChanged(true);a=ctl.get();idle();tap(yes);kept(true);}
 @Test public void historyControlCannotActForReplacementDialog(){AlertDialog old=open(false);View late=old.getButton(-1);tap(old.getButton(-2));
  AlertDialog fresh=open(false);tap(late);assertTrue("new confirmation untouched",fresh.isShowing());kept(true);tap(fresh.getButton(-1));kept(false);}
 @Test public void fullResetCannotRepeatAfterSavingNewPlan(){View yes=open(true).getButton(-1);tap(yes);assertTrue(s.plans(app).isEmpty());long id=s.addPlan(app,"After reset",LocalDate.now().plusDays(3),35);assertEquals(id,s.plans(app).get(0).getId());
  tap(yes);assertEquals("replacement kept",1,s.plans(app).size());assertEquals(id,s.plans(app).get(0).getId());}
}
