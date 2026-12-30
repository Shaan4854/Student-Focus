import android.app.*;import android.os.*;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;
/** Exercise real Planner views and local SQLite; posts represent clicks already queued for UI dispatch. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class PlannerCommitQA {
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
 void twice(View b){Handler h=new Handler(Looper.getMainLooper());h.post(()->b.performClick());h.post(()->b.performClick());idle();}
 int weekly(){return s.timetable(a).size();}int exams(){return s.plans(a).size();}
 void cancelThenSave(boolean weekly){open(weekly);Button cancel=d.getButton(-2),save=save();Handler h=new Handler(Looper.getMainLooper());h.post(()->cancel.performClick());h.post(()->save.performClick());idle();}
 @Test public void firstQueuedCancelWinsOnExam(){cancelThenSave(false);assertEquals(0,exams());}
 @Test public void firstQueuedCancelWinsOnWeekly(){cancelThenSave(true);assertEquals(0,weekly());}
 @Test public void examRapidSaveCommitsExactlyOnce(){open(false);twice(save());assertEquals(1,exams());}
 @Test public void dismissedNewExamNeverSaves(){open(false);Button late=save();press(d.getButton(-2));press(late);assertEquals(0,exams());}
 @Test public void dismissedNewWeeklyNeverSaves(){open(true);Button late=save();press(d.getButton(-2));press(late);assertEquals(0,weekly());}
 @Test public void datePickerBlocksQueuedExamSave(){open(false);Button b=save();press(walk(d.getWindow().getDecorView(),"Exam date ·",true));press(b);assertTrue(d.isShowing());assertEquals(0,exams());}
 @Test public void timePickerBlocksQueuedSlotSave(){open(true);Button b=save();press(walk(d.getWindow().getDecorView(),"Start ·",true));press(b);assertTrue(d.isShowing());assertEquals(0,weekly());}
 @Test public void parentCancelWithdrawsOverlapPermission(){s.addBlock(a,"Other",1,960,40);open(true);press(save());AlertDialog child=latest();assertNotSame(d,child);Button yes=child.getButton(-1);
  press(d.getButton(-2));assertFalse("no orphan confirmation",child.isShowing());press(yes);assertEquals(1,weekly());}
 @Test public void duplicateOverlapConfirmationNoDuplicateRows(){s.addBlock(a,"Other",1,960,40);open(true);press(save());AlertDialog child=latest();twice(child.getButton(-1));assertEquals(2,weekly());}
 @Test public void explicitOverlapPermissionCanAllowARealSecondBlock(){s.addBlock(a,"Other",1,960,40);open(true);press(save());press(latest().getButton(-1));assertEquals(2,weekly());assertFalse(d.isShowing());}
 @Test public void adjustTimeReturnsToEditableDraft(){s.addBlock(a,"Other",1,960,40);open(true);press(save());press(latest().getButton(-2));assertTrue(d.isShowing());assertEquals(1,weekly());press(save());press(latest().getButton(-1));assertEquals(2,weekly());}
 @Test public void cancelledDeleteCannotRemoveWeeklySlot(){s.addBlock(a,"Other",1,960,40);mainTap("Weekly plan");mainTap("Edit slot");d=latest();press(d.getButton(-3));AlertDialog child=latest();Button late=child.getButton(-1);press(d.getButton(-2));press(late);assertEquals(1,weekly());}
 @Test public void cancelledDeleteCannotRemoveExam(){open(false);press(save());mainTap("Edit plan");d=latest();press(d.getButton(-3));AlertDialog child=latest();Button late=child.getButton(-1);press(d.getButton(-2));press(late);assertEquals(1,exams());}
 @Test public void normalExamDeleteStillWorks(){open(false);press(save());mainTap("Edit plan");d=latest();press(d.getButton(-3));press(latest().getButton(-1));assertEquals(0,exams());}
 @Test public void normalSlotDeleteStillWorks(){open(true);press(save());mainTap("Edit slot");d=latest();press(d.getButton(-3));press(latest().getButton(-1));assertEquals(0,weekly());}
 @Test public void chosenDateAppliesBeforeExamSave(){open(false);press(walk(d.getWindow().getDecorView(),"Exam date ·",true));
  DatePickerDialog picker=(DatePickerDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
  picker.updateDate(2029,2,17);press(picker.getButton(-1));assertTrue(d.isShowing());press(save());assertEquals(java.time.LocalDate.of(2029,3,17),s.plans(a).get(0).getDay());}
 @Test public void chosenTimeAppliesBeforeSlotSave(){open(true);press(walk(d.getWindow().getDecorView(),"Start ·",true));
  TimePickerDialog picker=(TimePickerDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
  picker.updateTime(13,17);press(picker.getButton(-1));assertTrue(d.isShowing());press(save());assertEquals(13*60+17,s.timetable(a).get(0).getAtMinute());}
}
