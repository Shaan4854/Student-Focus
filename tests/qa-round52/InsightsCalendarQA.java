import android.app.*;import android.content.*;import android.database.sqlite.*;import android.os.*;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import java.time.*;import java.util.*;import java.lang.reflect.Field;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class InsightsCalendarQA {
 Application app;MainActivity a;ActivityController<MainActivity> ctl;SessionStore store=SessionStore.INSTANCE;
 LocalDate day=LocalDate.of(2026,12,29);TimeZone original;
 @Before public void start()throws Exception{
  app=RuntimeEnvironment.getApplication();assertEquals(System.getProperty("planner.qa.locale").substring(0,2),app.getResources().getConfiguration().getLocales().get(0).getLanguage());
  for(String name:Arrays.asList("ledger","loaded","cached","lastPrune")){
   Field f=SessionStore.class.getDeclaredField(name);f.setAccessible(true);
   if(name.equals("ledger")&&f.get(store)!=null)((SQLiteOpenHelper)f.get(store)).close();
   f.set(store,name.equals("loaded")?Boolean.FALSE:null);
  }app.deleteDatabase("study_ledger_v1.db");original=TimeZone.getDefault();TimeZone.setDefault(TimeZone.getTimeZone("UTC"));step(0);assertEquals(day,LocalDate.now());
  ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();idle();
 }
 @After public void done(){if(ctl!=null)ctl.pause().stop().destroy();TimeZone.setDefault(original);}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 void step(int i)throws Exception{java.nio.file.Files.write(java.nio.file.Paths.get(System.getenv("PLANNER_CLOCK_FILE")),new byte[]{(byte)('0'+i)},java.nio.file.StandardOpenOption.WRITE);}
 void signal(String action){app.sendBroadcast(new Intent(action));idle();}
 void midnight()throws Exception{step(1);assertEquals(day.plusDays(1),LocalDate.now());signal(Intent.ACTION_DATE_CHANGED);}
 void zone(String name){TimeZone.setDefault(TimeZone.getTimeZone(name));signal(Intent.ACTION_TIMEZONE_CHANGED);}
 View find(View v,String txt,boolean prefix){if(v instanceof TextView){String s=((TextView)v).getText().toString();if(prefix?s.startsWith(txt):s.equals(txt))return v;}
 if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View c=find(g.getChildAt(i),txt,prefix);if(c!=null)return c;}}return null;}
 View view(String s){return find(a.getWindow().getDecorView(),s,false);}View prefix(String s){return find(a.getWindow().getDecorView(),s,true);}
 void click(View v){assertNotNull("UI control exists",v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.performClick());idle();}
 void show(){a.navigate("insights");idle();assertNotNull(view("Your rhythm"));}
 void add(LocalDate d,String subject,int mins){long when=d.atTime(12,0).toInstant(ZoneOffset.UTC).toEpochMilli();
 SQLiteDatabase db=SQLiteDatabase.openDatabase(a.getDatabasePath("study_ledger_v1.db").getPath(),null,SQLiteDatabase.OPEN_READWRITE);
 try{db.execSQL("INSERT INTO journal(id,start,ended,day,subject,mode,study,result) VALUES(?,?,?,?,?,?,?,?)",new Object[]{subject,when-mins*60000L,when,d.toString(),subject,"Countdown",mins*60000L,"Completed"});}finally{db.close();}}
 AlertDialog picker(){click(view("Select a day"));AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d.isShowing());return d;}
 void choice(AlertDialog d,int i){ListView l=d.getListView();assertTrue(l.performItemClick(l.getChildAt(i),i,l.getAdapter().getItemId(i)));idle();}
 @Test public void todaySubjectAndChartFollowMidnight()throws Exception{
  add(day,"Geometry",7);show();click(view("Today"));assertNotNull(view("Geometry   ·   7 min"));assertNotNull(prefix("Today  ·  7 min"));
  midnight();assertNull("Yesterday is not today's subject total",view("Geometry   ·   7 min"));assertTrue("Today's selected period must survive",view("Today").isSelected());
  assertNotNull(prefix("Today  ·  0 min"));assertNotNull(view("No sessions in this period."));assertEquals(1,store.dayCount(a,day));}
 @Test public void sevenDayWindowDropsExpiredDay()throws Exception{
  add(day.minusDays(6),"Old edge",9);add(day,"Current",7);show();assertNotNull(view("16 min"));assertNotNull(view("Old edge   ·   9 min"));
  midnight();assertNull("Day -7 is outside the new rolling window",view("Old edge   ·   9 min"));assertNotNull(view("7 min"));
  assertNotNull("Not deleted from Recent sessions",view("Old edge"));assertEquals(2,store.entries(a,10,0).size());}
 @Test public void examAndLoggedPlanUpdateInBothDirections()throws Exception{
  store.addPlan(a,"Chemistry",day,20);store.addPlan(a,"Physics",day.plusDays(1),40);add(day,"Biology",8);show();
  assertNotNull(view("Next exam · Chemistry"));assertNotNull(view("Plan 0 min · Logged 8 min"));
  zone("Asia/Kolkata");assertEquals(day.plusDays(1),LocalDate.now());assertNotNull("The next actual exam changes",view("Next exam · Physics"));assertNotNull(view("Plan 0 min · Logged 0 min"));
  zone("UTC");assertNotNull(view("Next exam · Chemistry"));assertEquals(2,store.plans(a).size());}
 @Test public void sameDaySignalsDoNotRebuildAndOtherPageIsIndependent(){
  show();View first=view("Your rhythm");signal(Intent.ACTION_TIME_CHANGED);signal(Intent.ACTION_DATE_CHANGED);assertSame(first,view("Your rhythm"));
  a.navigate("plan");idle();zone("Asia/Kolkata");assertNull(view("Your rhythm"));show();assertNotNull(prefix("Today  ·  0 min"));}
 @Test public void historicalDayRetainedThenFallsOutOfRange()throws Exception{
  add(day.minusDays(5),"Earlier",4);show();choice(picker(),1);assertNotNull(prefix(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).format(day.minusDays(5))+"  ·  4 min"));
  midnight();assertNotNull("Still in range",prefix(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).format(day.minusDays(5))+"  ·  4 min"));
  step(2);signal(Intent.ACTION_TIME_CHANGED);assertNotNull("Evicted selection returns to today",prefix("Today  ·  0 min"));assertEquals(1,store.dayCount(a,day.minusDays(5)));}
 @Test public void openOldDayPickerCannotApplyStaleDates()throws Exception{
  show();AlertDialog first=picker();midnight();assertFalse("Old day list must not remain actionable",first.isShowing());
  AlertDialog fresh=picker();String end=fresh.getListView().getAdapter().getItem(6).toString();
  assertTrue(end,end.startsWith(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).format(day.plusDays(1))));fresh.dismiss();}
 @Test public void compactMonthSurvivesNewYearAndOldPickerCannotChangeIt()throws Exception{
  RuntimeEnvironment.setQualifiers("+w320dp");assertTrue(a.getResources().getConfiguration().screenWidthDp<340);
  add(day,"December",5);show();click(view("Subject totals · 7 days"));choice(ShadowAlertDialog.getLatestAlertDialog(),2);
  assertNotNull(view("Subject totals · Month"));assertNotNull(view("December   ·   5 min"));
  click(view("Subject totals · Month"));AlertDialog old=ShadowAlertDialog.getLatestAlertDialog();
  step(2);signal(Intent.ACTION_TIME_CHANGED);assertFalse(old.isShowing());
  assertNotNull(view("Subject totals · Month"));assertNotNull(view("No sessions in this period."));assertNull(view("December   ·   5 min"));
  ListView stale=old.getListView();stale.performItemClick(stale.getChildAt(0),0,stale.getAdapter().getItemId(0));idle();
  step(0);signal(Intent.ACTION_TIME_CHANGED);assertNotNull("Detached callback did not select Today",view("Subject totals · Month"));assertNotNull(view("December   ·   5 min"));
 }
 @Test public void sameCivilDayZoneChangeUpdatesVisibleFinishTime(){
  android.provider.Settings.System.putString(a.getContentResolver(),android.provider.Settings.System.TIME_12_24,"24");
  add(day,"Named",4);show();TextView label=(TextView)view("Named");ViewGroup row=(ViewGroup)label.getParent();String utc=((TextView)row.getChildAt(2)).getText().toString();assertTrue(utc,utc.contains("12:00"));
  zone("America/New_York");assertEquals(day,LocalDate.now());TextView local=(TextView)view("Named");String t=((TextView)((ViewGroup)local.getParent()).getChildAt(2)).getText().toString();assertTrue("Local timestamp should become 07:00, not "+t,t.contains("07:00"));assertEquals(1,store.dayCount(a,day));
 }
 @Test public void backgroundDoesNotRepaintAndResumeRecovers()throws Exception{
  store.addPlan(a,"First",day,5);store.addPlan(a,"Next",day.plusDays(1),7);show();View old=view("Next exam · First");assertNotNull(old);
  ctl.pause();midnight();assertSame(old,view("Next exam · First"));ctl.resume().windowFocusChanged(true);idle();
  assertNotNull(view("Next exam · Next"));assertEquals(2,store.plans(a).size());}
}
