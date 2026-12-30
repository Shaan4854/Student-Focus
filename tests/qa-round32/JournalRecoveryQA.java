import android.app.*;
import android.content.*;
import android.database.sqlite.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import java.time.*;
import java.util.*;
import java.lang.reflect.Field;
import java.time.zone.ZoneOffsetTransition;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class JournalRecoveryQA {
 final SessionStore store=SessionStore.INSTANCE;
 Application app;MainActivity a;ActivityController<MainActivity> ctl;TimeZone original;
 static final String EAST="Pacific/Kiritimati",WEST="Etc/GMT+12",UTC="UTC",FOLD="America/New_York";
 void setField(String name,Object value)throws Exception{Field f=SessionStore.class.getDeclaredField(name);f.setAccessible(true);f.set(store,value);}
 @Before public void setup() throws Exception{
  original=TimeZone.getDefault();zone(UTC);app=RuntimeEnvironment.getApplication();
  String locale=System.getProperty("timer.qa.locale","en-rUS");assertEquals(locale.substring(0,2),app.getResources().getConfiguration().getLocales().get(0).getLanguage());
  Field f=SessionStore.class.getDeclaredField("ledger");f.setAccessible(true);
  if(f.get(store)!=null)((SQLiteOpenHelper)f.get(store)).close();
  setField("ledger",null);setField("loaded",false);setField("cached",null);setField("lastPrune",null);app.deleteDatabase("study_ledger_v1.db");
  ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();idle();
 }
 @After public void done(){if(ctl!=null)ctl.pause().stop().destroy();TimeZone.setDefault(original);}
 void zone(String s){TimeZone.setDefault(TimeZone.getTimeZone(s));assertEquals(s,ZoneId.systemDefault().getId());}
 void format(String s){Settings.System.putString(a.getContentResolver(),Settings.System.TIME_12_24,s);}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 View root(){return a.getWindow().getDecorView();}
 TextView find(View v,String key){if(v instanceof TextView && key.contentEquals(((TextView)v).getText()))return (TextView)v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){TextView child=find(g.getChildAt(i),key);if(child!=null)return child;}}return null;}
 View desc(View v,String key){if(v.isClickable()&&v.getContentDescription()!=null&&Arrays.asList(v.getContentDescription().toString().split(", ")).contains(key))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=desc(g.getChildAt(i),key);if(x!=null)return x;}}return null;}
 void click(View v){assertNotNull("missing UI control",v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.isEnabled());assertTrue(v.performClick());idle();}
 void insights(){click(desc(root(),"Insights"));assertNotNull("real Insights",find(root(),"Your rhythm"));}
 AlertDialog history(){click(find(root(),"History"));AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d.isShowing());return d;}
 String subtitle(View root,String subject){TextView t=find(root,subject);assertNotNull("record missing: "+subject,t);ViewGroup parent=(ViewGroup)t.getParent();assertEquals(t,parent.getChildAt(0));return ((TextView)parent.getChildAt(2)).getText().toString();}
 FocusEntry realSave(String s,String filingZone){zone(filingZone);assertTrue(store.start(a,"Stopwatch",s,25,5,1));assertNotNull(store.snapshot(a));store.end(a);List<FocusEntry> es=store.entries(a,10,0);assertEquals(1,es.size());return es.get(0);}
 void seed(String id,String subject,Instant instant,String day){
  SQLiteDatabase db=SQLiteDatabase.openDatabase(a.getDatabasePath("study_ledger_v1.db").getPath(),null,SQLiteDatabase.OPEN_READWRITE);
  try{db.execSQL("INSERT INTO journal(id,start,ended,day,subject,mode,study,result) VALUES(?,?,?,?,?,?,?,?)",new Object[]{id,instant.toEpochMilli()-120000,instant.toEpochMilli(),day,subject,"Countdown",120000,"Ended"});}finally{db.close();}
 }
 LocalDate today(){return LocalDate.now();}
 String malformed(){return today().minusDays(1)+"?unassigned";}
 void mixed(){
  for(int n=0;n<3;n++)seed("ok"+n,"Valid",Instant.now().minusSeconds(n),today().minusDays(n).toString());
  seed("odd","Unassigned",Instant.now().minusSeconds(100),malformed());
 }
 void putNull(){seed("null","No recorded day",Instant.now().minusSeconds(120),null);}
 int count(String subject){try(SQLiteDatabase db=a.openOrCreateDatabase("study_ledger_v1.db",0,null);
   android.database.Cursor q=db.rawQuery("SELECT COUNT(*) FROM journal WHERE subject=?",new String[]{subject})){assertTrue(q.moveToFirst());return q.getInt(0);}}
 @Test public void insightsHistoryAndPickerUseRealControls(){mixed();insights();
  AlertDialog d=history();assertNotNull(find(d.getWindow().getDecorView(),"Unassigned"));d.dismiss();
  click(find(root(),"Export study records"));Intent chooser=Shadows.shadowOf((Activity)a).getNextStartedActivityForResult().intent;
  assertEquals(Intent.ACTION_CREATE_DOCUMENT,chooser.getAction());assertEquals("application/json",chooser.getType());assertEquals(1,count("Unassigned"));}
 @Test public void sevenRealDaysNeverAssignAFalseDay(){mixed();Map<LocalDate,Long> days=store.lastWeek(a,today());
  assertEquals(7,days.size());assertEquals(360000L,days.values().stream().mapToLong(v->v).sum());assertEquals(3,store.streak(a,today()));}
 @Test public void periodTotalsAndAllHistoryRespectDifferentPromises(){mixed();
  assertEquals(1,store.subjects(a,today().minusDays(6),today()).size());
  assertEquals(Integer.valueOf(3),store.resultCounts(a,today().minusDays(6),today()).get("Ended"));
  assertEquals(3,store.filteredEntries(a,null,null,today().minusDays(6),today(),13,0).size());assertEquals(4,store.filteredEntries(a,null,null,null,null,13,0).size());}
 @Test public void epochDoesNotGuessAMissingOrMalformedDay()throws Exception{mixed();putNull();
  JSONObject doc=new JSONObject(store.exportJson(a));assertEquals(5,doc.getJSONArray("sessions").length());
  JSONArray warnings=doc.getJSONArray("warnings");assertEquals(1,warnings.length());assertEquals("invalid_session_day",warnings.getJSONObject(0).getString("code"));assertEquals(2,warnings.getJSONObject(0).getInt("count"));
  boolean hasNull=false,hasOdd=false;for(int i=0;i<5;i++){JSONObject r=doc.getJSONArray("sessions").getJSONObject(i);
   if(r.getString("subject").equals("No recorded day"))hasNull=r.has("finish_local_day")&&r.isNull("finish_local_day");
   if(r.getString("subject").equals("Unassigned"))hasOdd=malformed().equals(r.getString("finish_local_day"));}
  assertTrue(hasOdd);assertTrue(hasNull);assertEquals(1,count("No recorded day"));assertEquals(1,count("Unassigned"));}
 @Test public void missingDayDoesNotTakeDownRecentOrHistory(){putNull();insights();
  assertTrue(subtitle(root(),"No recorded day").contains("Study day unavailable"));
  AlertDialog d=history();assertTrue(subtitle(d.getWindow().getDecorView(),"No recorded day").contains("Study day unavailable"));d.dismiss();}
 @Test public void obsoleteValidDatesExpireButUnparseableOnesAreNotDestroyed()throws Exception{
  store.lastWeek(a,today());org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(61));
  assertFalse("fixture must establish the real retention clock before injecting old rows",store.retentionDeferred(a));seed("expiry","Truly old",Instant.now().minusSeconds(10),today().minusDays(365).toString());
  seed("sentinel","Keep unknown",Instant.now().minusSeconds(20),"0000-N/A");
  seed("edge","Last day inside",Instant.now().minusSeconds(30),today().minusDays(364).toString());
  setField("lastPrune",null);store.entries(a,100,0);assertEquals(0,count("Truly old"));assertEquals(1,count("Keep unknown"));assertEquals(1,count("Last day inside"));}
 @Test public void leapDaysAndInvalidCalendarDatesDoNotMix()throws Exception{
  LocalDate feb28=LocalDate.of(2024,2,28),feb29=feb28.plusDays(1),mar1=feb29.plusDays(1);
  seed("leap","Leap",Instant.now(),feb29.toString());seed("impossible","Not dated",Instant.now(),"2024-02-30");
  assertEquals(1,store.subjects(a,feb28,mar1).size());assertEquals(1,store.filteredEntries(a,null,null,feb28,mar1,20,0).size());
  assertEquals(Long.valueOf(120000),store.lastWeek(a,mar1).get(feb29));assertEquals(1,store.streak(a,mar1));assertEquals(1,count("Not dated"));}
 @Test public void healthyArchiveAndEpochZonePreserved()throws Exception{LocalDate valid=today().minusDays(2);
  seed("healthy","Valid",Instant.now(),valid.toString());JSONObject doc=new JSONObject(store.exportJson(a));
  assertFalse(doc.has("warnings"));assertEquals(5,doc.length());assertEquals(valid.toString(),doc.getJSONArray("sessions").getJSONObject(0).getString("finish_local_day"));
  assertEquals(Long.valueOf(120000),store.lastWeek(a,today()).get(valid));assertEquals(0,store.streak(a,today()));}
}
