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
public class HistoryClockQA {
 final SessionStore store=SessionStore.INSTANCE;
 Application app;MainActivity a;ActivityController<MainActivity> ctl;TimeZone original;
 static final String EAST="Pacific/Kiritimati",WEST="Etc/GMT+12",UTC="UTC",FOLD="America/New_York";
 void setField(String name,Object value)throws Exception{Field f=SessionStore.class.getDeclaredField(name);f.setAccessible(true);f.set(store,value);}
 @Before public void setup() throws Exception{
  original=TimeZone.getDefault();zone(UTC);app=RuntimeEnvironment.getApplication();
  String locale=System.getProperty("history.qa.locale","en-rUS");assertEquals(locale.substring(0,2),app.getResources().getConfiguration().getLocales().get(0).getLanguage());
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
 void captureRow(View root,String file,String subject){
  String dir=System.getenv("FOCUS_QA_EVIDENCE_DIR");if(dir==null)return;
  TextView t=find(root,subject);assertNotNull(t);View row=(View)((View)t.getParent()).getParent();assertTrue(row.getWidth()>0&&row.getHeight()>0);
  android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(row.getWidth(),row.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
  row.draw(new android.graphics.Canvas(b));try(java.io.FileOutputStream stream=new java.io.FileOutputStream(new java.io.File(dir,file))){assertTrue(b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream));}
  catch(java.io.IOException e){throw new AssertionError(e);}finally{b.recycle();}
  System.out.println("Synthetic "+file+": "+subtitle(root,subject).replace("\n"," | "));}
 void assertDate(View root,FocusEntry e){String actual=subtitle(root,e.getSubject());String date=Instant.ofEpochMilli(e.getEnd()).atZone(ZoneId.systemDefault()).toLocalDate().toString();
 assertNotEquals("fixture crosses calendar date",e.getDay(),date);
 assertTrue("Rendered timestamp must use viewed day "+date+"; actually: "+actual,actual.startsWith(date+" · "));
 assertTrue("Keep the filed study day separately: "+actual,actual.contains("Study day "+e.getDay()));}
 @Test public void recentWestwardCrossingUsesTrueFinishDate(){FocusEntry e=realSave("Westward study",EAST);zone(WEST);insights();assertDate(root(),e);}
 @Test public void historyEastwardCrossingUsesTrueFinishDate(){FocusEntry e=realSave("Eastward study",WEST);zone(EAST);insights();AlertDialog d=history();assertDate(d.getWindow().getDecorView(),e);d.dismiss();}
 @Test public void sameWallMinuteOnFallBackIsUnambiguousInBothLists(){
  zone(FOLD);ZoneId zone=ZoneId.of(FOLD);ZoneOffsetTransition t=zone.getRules().previousTransition(Instant.now());
  while(t!=null&&!t.isOverlap())t=zone.getRules().previousTransition(t.getInstant().minusSeconds(1));assertNotNull(t);
  Instant lateInstant=t.getInstant().plusSeconds(1800),earlyInstant=lateInstant.minusSeconds(3600);String day=lateInstant.atZone(zone).toLocalDate().toString();
  assertEquals(earlyInstant.atZone(zone).toLocalDateTime(),lateInstant.atZone(zone).toLocalDateTime());
  seed("early","Early lesson",earlyInstant,day);seed("late","Late lesson",lateInstant,day);
  insights();String a=subtitle(root(),"Early lesson"),b=subtitle(root(),"Late lesson");
  assertTrue("first repeated 01:30 must identify summer offset: "+a,a.contains("UTC-04:00"));assertTrue("second must identify winter offset: "+b,b.contains("UTC-05:00"));
  AlertDialog d=history();View r=d.getWindow().getDecorView();
  assertTrue(subtitle(r,"Early lesson").contains("UTC-04:00"));assertTrue(subtitle(r,"Late lesson").contains("UTC-05:00"));d.dismiss();
 }
 @Test public void honorSystem24HourChoice(){zone(UTC);format("24");assertTrue(android.text.format.DateFormat.is24HourFormat(a));String day=LocalDate.now().toString();Instant i=Instant.parse(day+"T18:45:00Z");
  seed("24","Clock preference",i,day);insights();assertTrue(subtitle(root(),"Clock preference"),subtitle(root(),"Clock preference").contains("18:45"));AlertDialog d=history();assertTrue(subtitle(d.getWindow().getDecorView(),"Clock preference").contains("18:45"));d.dismiss();
 }
 @Test public void honorSystem12HourChoice(){zone(UTC);format("12");assertFalse(android.text.format.DateFormat.is24HourFormat(a));String day=LocalDate.now().toString();Instant i=Instant.parse(day+"T18:45:00Z");
  seed("12","Twelve hour",i,day);insights();String t=subtitle(root(),"Twelve hour");assertFalse(t,t.contains("18:45"));assertTrue(t,t.contains("6:45"));assertTrue(t.toUpperCase(Locale.ROOT).contains("PM"));}
 @Test public void exportAndWeekTotalsKeepOriginalAttribution(){FocusEntry e=realSave("Untouched record",EAST);zone(WEST);insights();AlertDialog d=history();d.dismiss();
  assertEquals(1,store.dayCount(a,LocalDate.parse(e.getDay())));assertEquals(0,store.dayCount(a,Instant.ofEpochMilli(e.getEnd()).atZone(ZoneId.systemDefault()).toLocalDate()));
  try{JSONObject row=new JSONObject(store.exportJson(a)).getJSONArray("sessions").getJSONObject(0);assertEquals(e.getDay(),row.getString("finish_local_day"));assertEquals(e.getEnd(),row.getLong("ended_epoch_ms"));}catch(Exception x){throw new AssertionError(x);}
  assertEquals(1,store.entries(a,100,0).size());assertNull(store.snapshot(a));
 }
 @Test public void indiaHalfHourOffsetAndActualClockAreBothVisible(){
  zone("Asia/Kolkata");format("24");String day=LocalDate.now().toString();Instant i=Instant.parse(day+"T02:15:00Z");
  seed("india","Indian clock",i,day);insights();String t=subtitle(root(),"Indian clock");assertTrue(t,t.contains("07:45 UTC+05:30"));
 }
 @Test public void sevenDayFilterStillUsesFiledStudyDayNotViewedFinishDate(){
  zone(UTC);LocalDate edge=LocalDate.now().minusDays(6);
  Instant t=edge.atTime(2,20).toInstant(ZoneOffset.UTC);
  seed("outside","Biology revision",t,t.atZone(ZoneId.of(WEST)).toLocalDate().toString());seed("inside","Physics practice",t.plusSeconds(60),edge.toString());
  insights();captureRow(root(),"recent.png","Biology revision");AlertDialog h=history();View r=h.getWindow().getDecorView();captureRow(r,"history.png","Biology revision");assertNotNull(find(r,"Biology revision"));assertNotNull(find(r,"Physics practice"));
  click(find(r,"All saved records"));AlertDialog p=ShadowAlertDialog.getLatestAlertDialog();
  ListView lv=p.getListView();assertEquals("Last 7 days",lv.getAdapter().getItem(1));assertTrue(lv.performItemClick(null,1,1));idle();
  click(find(r,"Apply filters"));assertNull(find(r,"Biology revision"));assertNotNull(find(r,"Physics practice"));h.dismiss();
 }
 @Test public void fontScaleTwoKeepsChangedDateAndTimeReadable(){
  RuntimeEnvironment.setFontScale(2f);try{
   FocusEntry e=realSave("Readable time",EAST);zone(WEST);insights();AlertDialog d=history();View r=d.getWindow().getDecorView();
   assertDate(r,e);TextView title=find(r,"Readable time");TextView row=(TextView)((ViewGroup)title.getParent()).getChildAt(2);
   android.text.Layout l=row.getLayout();assertNotNull("native row layout",l);int n=l.getLineCount();assertTrue(n>=2);
   assertEquals(row.getText().length(),l.getLineEnd(n-1));for(int i=0;i<n;i++)assertEquals(0,l.getEllipsisCount(i));assertTrue(l.getLineBottom(n-1)<=row.getHeight());
   System.out.println("History date row: "+row.getWidth()+"x"+row.getHeight()+" px, "+n+" lines @200%");d.dismiss();
  }finally{RuntimeEnvironment.setFontScale(1f);}
 }
 @Test public void sameDateDoesNotAddRedundantStudyDay(){FocusEntry e=realSave("Local time",UTC);insights();String t=subtitle(root(),"Local time");assertTrue(t,t.startsWith(e.getDay()+" · "));assertFalse(t,t.contains("Study day"));assertTrue(t,t.contains("Stopwatch"));assertTrue(t,t.contains("Ended")); }
}
