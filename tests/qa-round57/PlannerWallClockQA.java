import android.app.*;import android.os.*;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;
/** Exercise real Planner views and local SQLite; compare local wall minutes with the Android clock preference; no study session should start. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class PlannerWallClockQA {
 MainActivity a;ActivityController<MainActivity> ctl;SessionStore s=SessionStore.INSTANCE;AlertDialog d;
 @Before public void setup(){
  ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();idle();
  assertEquals(System.getProperty("timer.qa.locale").substring(0,2),a.getResources().getConfiguration().getLocales().get(0).getLanguage());
  for(WeeklyBlock row:s.timetable(a))s.removeBlock(a,row.getId());for(ExamPlan row:s.plans(a))s.removePlan(a,row.getId());
  FocusStore.Companion.get(a).getPrefs().edit().putInt("focus_plan_tab",0).putInt("focus_plan_day",1).apply();
  a.navigate("plan");idle();
 }
 @After public void tear(){AlertDialog f=latest();if(f!=null&&f.isShowing())f.dismiss();if(d!=null&&d.isShowing())d.dismiss();ctl.pause().stop().destroy();}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 AlertDialog latest(){return ShadowAlertDialog.getLatestAlertDialog();}
 View walk(View v,String t,boolean prefix){if(v instanceof TextView){TextView w=(TextView)v;CharSequence str=w.getText(); if(!t.equals("Subject")&&!t.equals("Exam or subject")&&str!=null&&(prefix?str.toString().startsWith(t):t.contentEquals(str)))return v;if(w instanceof EditText && t.equals(w.getHint()))return w;}
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=walk(g.getChildAt(i),t,prefix);if(x!=null)return x;}}return null;}
 void press(View x){assertNotNull(x);while(!x.isClickable())x=(View)x.getParent();x.performClick();idle();}
 void mainTap(String t){press(walk(a.getWindow().getDecorView(),t,false));}
 void open(boolean weekly){if(weekly)mainTap("Weekly plan");mainTap(weekly?"Add weekly slot":"Add exam plan");d=latest();
  ((EditText)walk(d.getWindow().getDecorView(),weekly?"Subject":"Exam or subject",false)).setText("Fixture algebra");}
 Button save(){return d.getButton(-1);}

 java.util.TimeZone originalZone=java.util.TimeZone.getDefault();
 @After public void restoreZone(){java.util.TimeZone.setDefault(originalZone);}
 void preference(String v){android.provider.Settings.System.putString(a.getContentResolver(),android.provider.Settings.System.TIME_12_24,v);}
 String expected(int minute){java.text.DateFormat f=android.text.format.DateFormat.getTimeFormat(a);java.util.Calendar c=java.util.Calendar.getInstance();c.clear();c.set(2028,java.util.Calendar.JANUARY,15,minute/60,minute%60);return f.format(c.getTime());}
 void row(String pref,int m,String zone){java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(zone));preference(pref);s.addBlock(a,"Literature",1,m,37);mainTap("Weekly plan");assertRow(m,37);
  assertEquals(m,s.timetable(a).get(0).getAtMinute());assertNull(s.snapshot(a));}
 void assertRow(int m,int n){String label=expected(m)+" · "+n+" min";assertNotNull("Missing visible weekly row label: "+label,walk(a.getWindow().getDecorView(),label,false));}
 void assertStart(int m){String label="Start · "+expected(m);assertNotNull("Missing visible editor label: "+label,walk(d.getWindow().getDecorView(),label,false));}
 TimePickerDialog picker(){press(walk(d.getWindow().getDecorView(),"Start ·",true));return (TimePickerDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();}
 @Test public void westOfUtcMidnightKeepsLocalDayAnd24HourSetting(){row("24",0,"America/Los_Angeles");}
 @Test public void indiaEveningHonors24HourOverride(){row("24",19*60+7,"Asia/Kolkata");}
 @Test public void middayHonors12HourChoice(){row("12",12*60+3,"Pacific/Kiritimati");}
 @Test public void noExplicitOverrideUsesDeviceDefault(){row(null,21*60+50,"Asia/Kolkata");}
 @Test public void changeSystemPreferenceAndReopenExistingSlot(){row("12",17*60+25,"Asia/Kolkata");preference("24");mainTap("Edit slot");d=latest();assertStart(17*60+25);press(d.getButton(-2));assertEquals(1,s.timetable(a).size());}
 @Test public void confirmedPickerEveningMatchesEditorAndPersistedList(){preference("24");open(true);TimePickerDialog pick=picker();pick.updateTime(23,58);press(pick.getButton(-1));assertStart(23*60+58);press(save());assertEquals(23*60+58,s.timetable(a).get(0).getAtMinute());assertRow(23*60+58,25);assertNull(s.snapshot(a));}
 @Test public void canceledPickerPreservesDraftAndStoredTime(){preference("12");open(true);TimePickerDialog pick=picker();pick.updateTime(22,53);press(pick.getButton(-2));assertStart(960);press(save());assertEquals(960,s.timetable(a).get(0).getAtMinute());assertRow(960,25);}
}
