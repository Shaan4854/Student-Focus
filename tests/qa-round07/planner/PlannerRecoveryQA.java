import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import java.time.*;
import java.util.*;
import java.lang.reflect.Field;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={30,35},qualifiers="w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class PlannerRecoveryQA {
 static final String DB="study_ledger_v1.db", BAD="2025-02-30";
 boolean base="baseline".equals(System.getProperty("qa.contract"));
 final SessionStore s=SessionStore.INSTANCE;
 Application app; MainActivity a; ActivityController<MainActivity> ctl;
 int checks=0;
 void check(boolean v,String msg){assertTrue(msg,v);checks++;System.out.println("PLANNER PASS "+Build.VERSION.SDK_INT+" "+msg);}
 @Before public void setUp() throws Exception{
  app=RuntimeEnvironment.getApplication();
  Field lf=SessionStore.class.getDeclaredField("ledger");lf.setAccessible(true);
  Object l=lf.get(s);if(l!=null)((SQLiteOpenHelper)l).close();lf.set(s,null);
  for(String f:new String[]{"cached","lastPrune"}){Field x=SessionStore.class.getDeclaredField(f);x.setAccessible(true);x.set(s,null);}
  Field loaded=SessionStore.class.getDeclaredField("loaded");loaded.setAccessible(true);loaded.setBoolean(s,false);
  app.deleteDatabase(DB);
  // The suite deliberately switches sub-tabs. Reset its selected sub-tab in the actual store.
  FocusStore.Companion.get(app).getPrefs().edit().putInt("focus_plan_tab",0).commit();
  ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();s.clearAll(app);
 }
 @After public void done(){ctl.pause().stop().destroy();System.out.println("PLANNER CHECKS api="+Build.VERSION.SDK_INT+" "+checks);}
 String scalar(String sql,Object... args){String[] av=Arrays.stream(args).map(Object::toString).toArray(String[]::new);
   try(SQLiteDatabase db=app.openOrCreateDatabase(DB,0,null);Cursor c=db.rawQuery(sql,av)){assertTrue(c.moveToFirst());return c.getString(0);}
 }
 void exec(String sql,Object... args){try(SQLiteDatabase db=app.openOrCreateDatabase(DB,0,null)){db.execSQL(sql,args);}}
 void bad(long id){exec("UPDATE plans SET day=? WHERE id=?",BAD,id);}
 String raw(long id){return scalar("SELECT day FROM plans WHERE id=?",id);}
 long add(String name){return s.addPlan(app,name,LocalDate.now().plusDays(3),35);}
 View find(View v,String key,boolean d){
  if(d?key.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()):v instanceof TextView && key.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View r=find(g.getChildAt(i),key,d);if(r!=null)return r;}}
  return null;
 }
 View txt(String label){return find(a.getWindow().getDecorView(),label,false);}
 View desc(String label){return find(a.getWindow().getDecorView(),label,true);}
 void click(View v){assertNotNull(v);while(v!=null&&!v.isClickable())v=v.getParent() instanceof View?(View)v.getParent():null;assertNotNull(v);assertTrue(v.performClick());}
 void layout(){Shadows.shadowOf(Looper.getMainLooper()).idle();View v=a.getWindow().getDecorView();v.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(640,View.MeasureSpec.EXACTLY));v.layout(0,0,360,640);}
 boolean enter(){
  try{a.navigate("plan");layout();return true;}catch(java.time.format.DateTimeParseException|SQLiteException e){System.out.println("ENTRY EXCEPTION "+e.getClass().getSimpleName());return false;}
 }
 DatePickerDialog prompt(String subject){click(desc("Choose exam date for "+subject));Dialog d=ShadowDialog.getLatestDialog();assertTrue(d instanceof DatePickerDialog);return (DatePickerDialog)d;}
 @Test public void mixedRepair()throws Exception{
  long ok=add("Physics"),bad=add("Legacy maths");bad(bad);s.addBlock(app,"Weekly fixture",1,600,15);
  check(BAD.equals(raw(bad)),"legacy fixture stored as actual invalid date");
  if(base){boolean throwsParse=false;try{s.plans(app);}catch(java.time.format.DateTimeParseException ex){throwsParse=true;}check(throwsParse,"baseline functional plans read throws");check(!enter(),"baseline user Plan tab fails to open");check(BAD.equals(raw(bad)),"baseline failure keeps original row");return;}
  check(enter(),"Plan opens");check(txt("Physics")!=null&&desc("Start 35 minute study block for Physics")!=null,"valid plan and start retained");
  check(txt("Legacy maths")!=null&&desc("Start 35 minute study block for Legacy maths")==null,"undated row cannot start");
  check(txt("Date unavailable. Choose the correct exam date to use this plan.")!=null,"visible localized row explanation");
  check(s.plans(app).size()==1&&s.plans(app).get(0).getId()==ok,"usable list contains only the valid date");
  check(BAD.equals(raw(bad)),"view does not change malformed date");
  JSONObject j=new JSONObject(s.exportJson(app));check(j.getJSONArray("warnings").getJSONObject(0).getInt("count")==1&&j.getJSONArray("exam_plans").length()==2,"archive keeps both rows and warning");
  DatePickerDialog d=prompt("Legacy maths");d.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();check(BAD.equals(raw(bad)),"cancel retains original");
  d.onClick(d,DialogInterface.BUTTON_POSITIVE);check(BAD.equals(raw(bad)),"late positive on a dismissed picker cannot write");
  DatePickerDialog stale=prompt("Legacy maths");exec("UPDATE plans SET subject=? WHERE id=?","Renamed elsewhere",bad);
  stale.getDatePicker().updateDate(2028,0,5);stale.getButton(DialogInterface.BUTTON_POSITIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();check(BAD.equals(raw(bad)),"stale subject rejects repair");
  a.refresh();DatePickerDialog fresh=prompt("Renamed elsewhere");fresh.getDatePicker().updateDate(2028,1,29);fresh.getButton(DialogInterface.BUTTON_POSITIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();
  check("2028-02-29".equals(raw(bad)),"explicit leap day saved to same row id");check("35".equals(scalar("SELECT goal FROM plans WHERE id=?",bad)),"existing block length preserved");
  check(s.plans(app).size()==2&&desc("Start 35 minute study block for Renamed elsewhere")!=null,"repaired row now usable");
  check(!new JSONObject(s.exportJson(app)).has("warnings")&&s.timetable(app).size()==1,"ordinary archive and weekly row intact");
  bad(bad);a.refresh();layout();click(desc("Start 35 minute study block for Physics"));layout();
  FocusSnapshot live=s.snapshot(app);check(live!=null&&"Physics".equals(live.getSubject())&&live.getPhase().getLength()==35L*60_000,"valid row actually starts despite another invalid date");
  check(BAD.equals(raw(bad))&&s.entries(app,20,0).isEmpty(),"starting valid row does not fix invalid data or invent history");
 }
 @Test public void allInvalidAndCapacity()throws Exception{
  long id=add("First");bad(id);for(int i=1;i<50;i++)exec("INSERT INTO plans(subject,day,goal) VALUES(?,?,?)","Legacy "+i,"not dated",20);
  if(base){check(!enter(),"baseline all malformed also fails Plan");return;}
  check(enter(),"all malformed screen opens");check(txt("Put your next exam on the horizon.")==null,"not a false empty state");check(desc("Choose exam date for First")!=null,"recovery offered for first plan");check(txt("Suggested study block")==null,"no invented study suggestion");
  check(s.plans(app).isEmpty(),"zero usable countdowns");check("50".equals(scalar("SELECT COUNT(*) FROM plans")),"all 50 originals remain");
  boolean capped=false;try{add("51st");}catch(IllegalArgumentException e){capped=true;}check(capped,"unavailable entries count toward cap");
  JSONObject j=new JSONObject(s.exportJson(app));check(j.getJSONArray("warnings").getJSONObject(0).getInt("count")==50,"archive warning count is exact");
 }
 @Test public void structuralFailureAndNormal()throws Exception{
  long id=add("Normal");check(enter()&&desc("Start 35 minute study block for Normal")!=null,"normal Plan still opens");
  check(new JSONObject(s.exportJson(app)).length()==5,"normal archive root unchanged");check(desc("Choose exam date for Normal")==null,"normal row has no repair prompt");
  a.navigate("today");exec("ALTER TABLE plans RENAME TO parked_plans");
  try{
   boolean errors=false;try{s.plans(app);}catch(SQLiteException e){errors=true;}check(errors,"database failure propagates in data layer");
   if(base){check(!enter(),"baseline missing table fails at Plan");}
   else {
    check(enter()&&txt("Exam plans unavailable")!=null,"honest unavailable state on unreadable table");check(txt("Add exam plan")==null&&txt("Put your next exam on the horizon.")==null,"no fake empty or add against broken store");
    click(txt("Weekly plan"));check(txt("Add weekly slot")!=null,"independent weekly tab reachable");
   }
   boolean failedExport=false;try{s.exportJson(app);}catch(SQLiteException e){failedExport=true;}check(failedExport,"structural export failure not hidden");
  }finally{exec("ALTER TABLE parked_plans RENAME TO plans");}
  check(s.plans(app).get(0).getId()==id,"original row still present after restoring fixture table");
 }
}
