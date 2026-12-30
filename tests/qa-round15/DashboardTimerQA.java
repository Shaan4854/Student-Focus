import android.app.*;import android.content.*;import android.database.Cursor;import android.database.sqlite.*;
import android.os.*;import android.provider.Settings;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;import java.lang.reflect.Field;import java.time.Duration;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class DashboardTimerQA {
 final SessionStore store=SessionStore.INSTANCE; MainActivity a;Application app;ActivityController<MainActivity> ctl;String id;
 void set(Object obj,String name,Object value)throws Exception{Field f=obj.getClass().getDeclaredField(name);f.setAccessible(true);f.set(obj,value);}
 void cold()throws Exception{
  Field f=SessionStore.class.getDeclaredField("ledger");f.setAccessible(true);SQLiteOpenHelper l=(SQLiteOpenHelper)f.get(store);if(l!=null)l.close();
  set(store,"ledger",null);set(store,"loaded",false);set(store,"cached",null);set(store,"lastPrune",null);set(LocalRetention.INSTANCE,"bootKey",null);
 }
 @Before public void setup()throws Exception{
  app=RuntimeEnvironment.getApplication();cold();app.deleteDatabase("study_ledger_v1.db");
  Settings.Global.putInt(app.getContentResolver(),"boot_count",4);
  assertEquals(System.getProperty("timer.qa.locale","en-rUS").substring(0,2),app.getResources().getConfiguration().getLocales().get(0).getLanguage());
  ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();idle();
 }
 @After public void done(){ctl.pause().stop().destroy();}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 void waitMs(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
 View find(View v,String key){if(v instanceof TextView && key.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View t=find(g.getChildAt(i),key);if(t!=null)return t;}}return null;}
 View view(String key){return find(a.getWindow().getDecorView(),key);}
 void click(String key){View v=view(key);assertNotNull(key,v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.performClick());idle();}
 void start(String mode,int work){
  // Seed the timer configuration, then start via the real Today primary control.
  FocusStore.Companion.get(app).getPrefs().edit().putString("draft_mode",mode).putString("draft_subject","Physics").putInt("draft_work",work).putInt("draft_rest",1).putInt("draft_rounds",2).commit();
  a.refreshTop();idle();click("Start session");FocusSnapshot s=store.snapshot(a);assertEquals(mode,s.getMode());id=s.getId();
  a.navigate("today");idle();assertNotNull(view("Open session"));assertTrue(a.hasWindowFocus());
 }
 long saved(){try(SQLiteDatabase db=SQLiteDatabase.openDatabase(app.getDatabasePath("study_ledger_v1.db").toString(),null,SQLiteDatabase.OPEN_READONLY);
  Cursor c=db.rawQuery("SELECT saved FROM live WHERE slot=1",null)){assertTrue(c.moveToFirst());return c.getLong(0);}}
 FocusEntry interrupt()throws Exception{Settings.Global.putInt(app.getContentResolver(),"boot_count",5);cold();assertNull(store.snapshot(a));
  FocusEntry e=store.entryById(a,id);assertNotNull(e);assertEquals("Interrupted",e.getResult());assertEquals(1,store.entries(a,10,0).size());return e;}
 @Test public void visibleCountdownRecoversTwoDisplayedMinutes()throws Exception{
  start("Countdown",25);waitMs(120500);assertNotNull(view("23 min"));long saved=saved();assertTrue("Durable visible minute: "+saved,saved>=120000&&saved<=120500);waitMs(400);
  FocusEntry e=interrupt();assertEquals(saved,e.getStudy());assertEquals("Physics",e.getSubject());}
 @Test public void visibleStopwatchRecoversElapsedMinute()throws Exception{
  start("Stopwatch",25);waitMs(61200);assertNotNull(view("1 min"));assertTrue(interrupt().getStudy()>=60000);}
 @Test public void workEndsAsBreakStarts()throws Exception{
  start("Pomodoro",1);waitMs(60500);assertNotNull(view("BREAK"));long first=saved();assertTrue("first work minute durable",first>=60000&&first<=60500);
  waitMs(35000);assertEquals(first,saved());assertEquals(60000,interrupt().getStudy());}
 @Test public void refreshesEarlyOrInSameMinuteDoNotWriteAgain(){
  start("Countdown",25);waitMs(30000);a.refreshTop();idle();assertEquals(0,saved());waitMs(31000);
  long recorded=saved();assertTrue(recorded>=60000);waitMs(25000);for(int i=0;i<4;i++)a.refreshTop();idle();assertEquals(recorded,saved());}
 @Test public void backgroundDoesNotAddWritesBeyondLifecycleCheckpoint()throws Exception{
  start("Stopwatch",25);waitMs(9000);ctl.pause().stop();long before=saved();assertTrue(before>=9000);
  waitMs(210000);assertEquals(before,saved());FocusEntry e=interrupt();assertEquals(before,e.getStudy());}
 @Test public void pausedSessionSurvivesColdRecoveryWithoutNewCredit()throws Exception{
  start("Countdown",25);waitMs(7200);click("Open session");click("Pause session");a.navigate("today");idle();assertNotNull(view("Resume session"));long before=saved();
  waitMs(180000);assertEquals(before,saved());Settings.Global.putInt(app.getContentResolver(),"boot_count",5);cold();
  FocusSnapshot s=store.snapshot(a);assertTrue(s.getPaused());assertEquals(before,s.getElapsed());assertTrue(store.entries(a,10,0).isEmpty());}
 @Test public void noFocusDoesNotSaveDashboardMinutes(){
  start("Countdown",25);ctl.windowFocusChanged(false);waitMs(61000);assertEquals(0,saved());}
 @Test public void sameBootColdReadKeepsUncheckpointedFraction()throws Exception{
  start("Countdown",25);waitMs(75200);long elapsed=store.snapshot(a).getElapsed();cold();assertEquals(elapsed,store.snapshot(a).getElapsed());assertTrue(store.entries(a,10,0).isEmpty());}
 @Test public void naturalCompletionRecordedOnlyOnce(){
  start("Countdown",1);waitMs(61000);assertNull(store.snapshot(a));FocusEntry e=store.entryById(a,id);assertEquals(60000,e.getStudy());assertEquals("Completed",e.getResult());assertEquals(1,store.entries(a,10,0).size());}
}
