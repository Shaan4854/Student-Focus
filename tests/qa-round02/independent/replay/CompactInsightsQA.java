import android.app.*;import android.content.*;
import android.view.*;import android.widget.*;
import android.graphics.Rect;
import android.database.sqlite.SQLiteDatabase;
import com.shaanguard.studyfocus.*;
import org.junit.Test;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
import java.time.*;import java.time.format.*;import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="w360dp-h640dp-port-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @SQLiteMode(SQLiteMode.Mode.NATIVE)
public class CompactInsightsQA extends FlowQA {
 @Override public void flows(){}
 @Test @Override public void matrix(){} 
 void ck(boolean x,String name){assertTrue(name,x);System.out.println("INSIGHTS PASS "+name);}
 String cmp(String p,String log){return "Plan "+p+" · Logged "+log;}
 @Test public void compact() throws Exception {
   SessionStore ss=SessionStore.INSTANCE;
   LocalDate today=LocalDate.now();
   int day=today.getDayOfWeek().getValue(),prev=day==1?7:day-1,next=day==7?1:day+1;
   ss.addBlock(app(),"Early Maths",day,60,40);
   ss.addBlock(app(),"Overlap Economics",day,90,30);
   ss.addBlock(app(),"Spill",prev,1430,30);
   ss.addBlock(app(),"Not today",next,60,90);
   // Fixture synthetic journal values; no device or user records.
   try(SQLiteDatabase db=app().openOrCreateDatabase("study_ledger_v1.db",0,null)){
     db.execSQL("INSERT INTO journal VALUES(?,?,?,?,?,?,?,?)",new Object[]{"fixture-today",1L,2L,today.toString(),"Maths","Countdown",25*60000L,"Completed"});
     db.execSQL("INSERT INTO journal VALUES(?,?,?,?,?,?,?,?)",new Object[]{"fixture-yesterday",3L,4L,today.minusDays(1).toString(),"Maths","Countdown",10*60000L,"Ended"});
   }
   prefs().edit().putString("theme_style","paper").putBoolean("dark",false).commit();
   ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();layout(a,360,600);
   tab(a,"Insights");
   String expected=cmp("1h 20m","25 min");
   ck(text(a,expected)!=null,"union of today's slots plus midnight spill = 80 min; logged 25 min only today's finish date");
   String date=today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM));
   View detail=prefix(a,date+" · 4 slots/week");
   ck(detail!=null&&visibleText(detail).contains("overlaps once")&&visibleText(detail).contains("Logged by finish date, not by slot."),"understandable date, actual intent count, overlap and no attendance inference");
   ck(prefix(a,"Next exam ·")==null,"absent upcoming exam yields no invented suggestion");
   ck(text(a,"Study by subject")!=null&&text(a,"History")!=null,"history and subject totals present");
   capture(a,"planned-insights-api"+a.getResources().getConfiguration().screenWidthDp,360,600);
   clickText(a,expected);ck(text(a,"Exams")!=null&&text(a,"Weekly plan")!=null,"row activates actual Plan page");
   if(text(a,"Add weekly slot")==null)clickText(a,"Weekly plan");
   ck(text(a,"Add weekly slot")!=null,"weekly plan editing remains reachable");
   ck(ss.timetable(a).size()==4&&ss.entries(a,20,0).size()==2&&ss.snapshot(a)==null,"navigation does not edit or acknowledge any plan, start timer, or mutate history");
   stop(ctl);
 }
 @Test public void empty() throws Exception {
   prefs().edit().putString("theme_style","paper").putBoolean("dark",false).commit();
   ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();layout(a,360,600);tab(a,"Insights");
   ck(text(a,cmp("0 min","0 min"))!=null,"empty plan vs empty journal truthful zeros");
   ck(prefix(a,"Next exam ·")==null,"no upcoming exam invented for empty ledger");
   ck(text(a,"No saved sessions this week")!=null,"empty session count explicitly zero");
   ck(SessionStore.INSTANCE.snapshot(a)==null,"viewing Insights does not start studying");
   stop(ctl);
 }
}
