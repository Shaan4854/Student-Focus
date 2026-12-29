import android.app.*;
import android.content.*;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import java.time.*;import java.util.*;import java.lang.reflect.Field;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class PlannerDayQA {
 static final String WEST="Pacific/Honolulu", EAST="Asia/Kolkata";
 final SessionStore store=SessionStore.INSTANCE;
 Application app;MainActivity a;ActivityController<MainActivity> ctl;LocalDate day;
 void reset(String name,Object value)throws Exception{Field f=SessionStore.class.getDeclaredField(name);f.setAccessible(true);f.set(store,value);}
 @Before public void start() throws Exception{
  app=RuntimeEnvironment.getApplication();
  String lang=System.getProperty("planner.qa.locale","en-rUS").substring(0,2);
  assertEquals(lang,app.getResources().getConfiguration().getLocales().get(0).getLanguage());
  Field f=SessionStore.class.getDeclaredField("ledger");f.setAccessible(true);
  if(f.get(store)!=null)((SQLiteOpenHelper)f.get(store)).close();
  reset("ledger",null);reset("loaded",false);reset("cached",null);reset("lastPrune",null);app.deleteDatabase("study_ledger_v1.db");
  step(0);TimeZone.setDefault(TimeZone.getTimeZone(WEST));day=LocalDate.now();assertEquals(LocalDate.of(2026,12,29),day);
  FocusStore.Companion.get(app).getPrefs().edit().putInt("focus_plan_tab",0).putBoolean("study_suggestions",true).commit();
  ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();
  store.addPlan(a,"Physics",day,25);store.addPlan(a,"Maths",day.plusDays(1),35);a.navigate("plan");idle();
 }
 @After public void done(){ctl.pause().stop().destroy();TimeZone.setDefault(TimeZone.getTimeZone("UTC"));}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 View find(View v,String k,int type){boolean m=type==2?k.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()):v instanceof TextView&&(type==1?((TextView)v).getText().toString().startsWith(k):k.contentEquals(((TextView)v).getText()));
 if(m)return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View child=find(g.getChildAt(i),k,type);if(child!=null)return child;}}return null;}
 View view(String key,int type){return find(a.getWindow().getDecorView(),key,type);}
 void click(View v){assertNotNull(v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.performClick());idle();}
 void broadcast(String zone,String action){TimeZone.setDefault(TimeZone.getTimeZone(zone));app.sendBroadcast(new Intent(action));idle();}
 void step(int n)throws Exception{
   java.nio.file.Files.write(java.nio.file.Paths.get(System.getenv("PLANNER_CLOCK_FILE")),new byte[]{(byte)('0'+n)},java.nio.file.StandardOpenOption.WRITE);
 }
 @Test public void midnightWithoutZoneChange()throws Exception{
  broadcast("UTC",Intent.ACTION_TIMEZONE_CHANGED);assertEquals(day,LocalDate.now());
  View first=view("Today ·",1),second=view("Tomorrow ·",1);assertNotNull(first);assertNotNull(second);
  step(1);broadcast("UTC",Intent.ACTION_DATE_CHANGED);assertEquals(day.plusDays(1),LocalDate.now());
  assertSame("Same-zone rollover updates existing row",first,view("Past exam ·",1));assertSame(second,view("Today ·",1));
  step(2);broadcast("UTC",Intent.ACTION_TIME_CHANGED);assertNull(view("Suggested study block",0));assertNull(view("Today ·",1));
  step(0);broadcast("UTC",Intent.ACTION_TIME_CHANGED);assertSame(first,view("Today ·",1));assertNotNull(view("Physics · 25 min",0));
  assertEquals(2,store.plans(a).size());assertNull(store.snapshot(a));
 }
 @Test public void visibleLabelsRollForwardAndBackInPlace(){
  TextView first=(TextView)view("Today ·",1);TextView second=(TextView)view("Tomorrow ·",1);assertNotNull(first);assertNotNull(second);
  broadcast(EAST,Intent.ACTION_TIMEZONE_CHANGED);assertEquals(day.plusDays(1),LocalDate.now());
  assertSame("Past exam after eastward date crossing",first,view("Past exam ·",1));assertSame(second,view("Today ·",1));
  broadcast(WEST,Intent.ACTION_TIMEZONE_CHANGED);assertSame(first,view("Today ·",1));assertSame(second,view("Tomorrow ·",1));
  assertNull(store.snapshot(a));assertEquals(0,store.entries(a,10,0).size());assertEquals(2,store.plans(a).size());
 }
 @Test public void suggestionMovesToNextActualPlan(){
  assertNotNull(view("Physics · 25 min",0));broadcast(EAST,Intent.ACTION_DATE_CHANGED);
  assertNull("Expired exam no longer recommended",view("Physics · 25 min",0));assertNotNull(view("Maths · 35 min",0));
  click(view("Suggested study block",0));AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d.isShowing());
  assertTrue(Shadows.shadowOf(d).getMessage().toString().contains("today"));d.getButton(-3).performClick();idle();
  broadcast(WEST,Intent.ACTION_TIME_CHANGED);assertNull("Dismiss preference is respected",view("Suggested study block",0));assertNull(store.snapshot(a));
 }
 @Test public void changedDatePreservesOpenExamDraft(){
  click(view("Edit exam plan for Maths",2));AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
  EditText subject=(EditText)find(d.getWindow().getDecorView(),"Maths",0);assertNotNull(subject);subject.setText("Draft maths");
  broadcast(EAST,Intent.ACTION_TIME_CHANGED);assertTrue(d.isShowing());assertEquals("Draft maths",subject.getText().toString());
  assertNotNull("Underlying date reflects change without losing draft",view("Past exam ·",1));
  d.getButton(-2).performClick();idle();assertEquals("Maths",store.plans(a).get(1).getSubject());
 }
 @Test public void weeklyAndBackgroundStayIsolated(){
  click(view("Weekly plan",0));View add=view("Add weekly slot",0);assertNotNull(add);broadcast(EAST,Intent.ACTION_DATE_CHANGED);assertSame(add,view("Add weekly slot",0));assertNull(view("Past exam ·",1));
  click(view("Exams",0));assertNotNull(view("Past exam ·",1));ctl.pause();broadcast(WEST,Intent.ACTION_TIMEZONE_CHANGED);
  assertNotNull(view("Past exam ·",1));ctl.resume().windowFocusChanged(true);idle();assertNotNull(view("Tomorrow ·",1));
 }
 @Test public void oldSuggestionCannotStartAndDuplicateEventsKeepRow(){
  View old=view("Physics · 25 min",0);click(old);AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();broadcast(EAST,Intent.ACTION_TIMEZONE_CHANGED);
  assertTrue(dialog.isShowing());dialog.getButton(-1).performClick();idle();assertNull(store.snapshot(a));assertNull(view("Physics · 25 min",0));
  View suggestion=view("Maths · 35 min",0);assertNotNull(suggestion);for(int i=0;i<3;i++)broadcast(EAST,Intent.ACTION_TIME_CHANGED);assertSame(suggestion,view("Maths · 35 min",0));
 }
}
