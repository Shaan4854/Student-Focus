import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.lang.reflect.Field;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

/** Two instances of the exported singleTop Activity, sharing real local preferences and SQLite.
 * Android can retain an older Activity below another task. We directly drive those lifecycle
 * states here, not an OEM task manager or launcher. Only normal controls edit the subjects. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class SubjectReturnQA {
 ActivityController<MainActivity> first,other; MainActivity a,b; boolean suspended;
 final SessionStore ledger=SessionStore.INSTANCE;
 static final String OLD="Vectors",NEW="रेखीय बीजगणित";
 @Before public void start() throws Exception{
  // Robolectric swaps sandbox application directories between methods; reset only fixture
  // singletons before either Activity is created. Neither database nor preferences is
  // cleared between the two Activity instances in a tested journey.
  for(String n:new String[]{"ledger","cached","loaded","lastPrune"}){
   Field f=SessionStore.class.getDeclaredField(n);f.setAccessible(true);
   if(n.equals("ledger")&&f.get(ledger)!=null)((SQLiteOpenHelper)f.get(ledger)).close();
   f.set(ledger,n.equals("loaded")?Boolean.FALSE:null);
  }
  Field store=FocusStore.class.getDeclaredField("INSTANCE");store.setAccessible(true);
  if(store.get(null)!=null){Field h=FocusStore.class.getDeclaredField("helper");h.setAccessible(true);((SQLiteOpenHelper)h.get(store.get(null))).close();}
  store.set(null,null);
  first=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=first.get();idle();
  assertEquals(System.getProperty("timer.qa.locale").substring(0,2),a.getResources().getConfiguration().getLocales().get(0).getLanguage());
  assertNull(ledger.snapshot(a));select(a,OLD,true); assertEquals(OLD,prefs(a).getString("draft_subject",""));
 }
 @After public void done(){if(other!=null)other.pause().stop().destroy();if(first!=null){if(suspended)first.destroy();else first.pause().stop().destroy();}}
 SharedPreferences prefs(MainActivity x){return FocusStore.Companion.get(x).getPrefs();}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 View find(View v,String key,int type){
  if(v.getVisibility()!=View.VISIBLE)return null;
  if(type==2 && v instanceof EditText && key.contentEquals(((EditText)v).getHint()))return v;
  if(type==3 && v.getContentDescription()!=null && key.contentEquals(v.getContentDescription()))return v;
  if(type<2 && v instanceof TextView){String text=((TextView)v).getText().toString();if(type==0?text.equals(key):text.startsWith(key))return v;}
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View hit=find(g.getChildAt(i),key,type);if(hit!=null)return hit;}}
  return null;
 }
 View locate(View root,String key,int t){View v=find(root,key,t);assertNotNull("Expected visible control: "+key,v);return v;}
 View root(MainActivity x){return x.getWindow().getDecorView();}
 void click(View v){assertNotNull(v);while(!v.isClickable())v=(View)v.getParent();v.performClick();idle();}
 void tap(MainActivity x,String s){click(locate(root(x),s,0));}
 AlertDialog last(){return ShadowAlertDialog.getLatestAlertDialog();}
 AlertDialog editing(MainActivity x,String value){click(locate(root(x),"Subject · ",1));AlertDialog d=last();assertTrue(d.isShowing());((EditText)locate(d.getWindow().getDecorView(),"Subject or task",2)).setText(value);return d;}
 void select(MainActivity x,String value,boolean save){AlertDialog d=editing(x,value);click(d.getButton(save?-1:-2));}
 void away(){first.windowFocusChanged(false).pause().stop();suspended=true;
   other=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);b=other.get();b.navigate("focus");idle();}
 void back(){other.windowFocusChanged(false).pause().stop().destroy();other=null;
   first.restart().start().resume().visible().windowFocusChanged(true);suspended=false;idle();}
 String sql(String statement){try(SQLiteDatabase db=SQLiteDatabase.openDatabase(a.getDatabasePath("study_ledger_v1.db").getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY);
  Cursor c=db.rawQuery(statement,null)){assertTrue(c.moveToFirst());return c.getString(0);}}
 void change(){away();select(b,NEW,true);tap(b,"45 min");assertEquals(NEW,prefs(b).getString("draft_subject",""));assertEquals(45,prefs(b).getInt("draft_work",0));}
 @Test public void returnShowsCurrentSubjectAndDurationInPlace(){View button=locate(root(a),"Start session",0);change();back();
  assertSame("keep accessible focus target, not rebuild entire dashboard",button,locate(root(a),"Start session",0));
  assertEquals("Start Countdown · 45 min for "+NEW,button.getContentDescription().toString());locate(root(a),"Subject · "+NEW,0);}
 @Test public void quickStartUsesLatestSubjectInSQLite(){change();back();tap(a,"Start session");
  assertEquals(NEW,sql("select subject from live"));assertEquals("2700000",sql("select work from live"));assertEquals("1",sql("select count(*) from live"));}
 @Test public void changingOnlyDurationKeepsSubject(){away();tap(b,"15 min");back();tap(a,"Start session");
  assertEquals(OLD,sql("select subject from live"));assertEquals("900000",sql("select work from live"));}
 @Test public void cancelledChangeNeverBecomesSelected(){away();select(b,"Discard this",false);back();tap(a,"Start session");assertEquals(OLD,sql("select subject from live"));assertEquals(25,prefs(a).getInt("last_started_work",0));}
 @Test public void retainedSubjectDialogKeepsTextWithoutRevertingNewTiming(){AlertDialog d=editing(a,"Trigonometry");change();back();
  assertTrue("foreground draft not dismissed",d.isShowing());click(d.getButton(-1));tap(a,"Start session");
  assertEquals("Trigonometry",sql("select subject from live"));assertEquals("2700000",sql("select work from live"));}
 @Test public void returnWithLiveSessionOpensExactlyTheExistingSession(){change();tap(b,"Start 45 min");String id=sql("select id from live");
  back();tap(a,"Open session");assertEquals(id,sql("select id from live"));assertEquals(NEW,sql("select subject from live"));assertEquals("0",sql("select count(*) from journal"));}
 @Test public void completedPreviousSubjectIsNeverRelabeled(){tap(a,"Start session");String oldId=sql("select id from live");ledger.end(a);a.navigate("today");idle();
  change();back();tap(a,"Start session");assertEquals(NEW,sql("select subject from live"));assertEquals(OLD,sql("select subject from journal"));assertEquals(oldId,sql("select id from journal"));assertEquals("1",sql("select count(*) from journal"));}
 @Test public void renamingExamLeavesSameNamedWeeklySlotAndCompletedHistoryAlone(){tap(a,"Start session");ledger.end(a);a.navigate("plan");idle();
  tap(a,"Add exam plan");AlertDialog exam=last();((EditText)locate(exam.getWindow().getDecorView(),"Exam or subject",2)).setText(OLD);click(exam.getButton(-1));
  tap(a,"Weekly plan");tap(a,"Add weekly slot");AlertDialog weekly=last();((EditText)locate(weekly.getWindow().getDecorView(),"Subject",2)).setText(OLD);click(weekly.getButton(-1));tap(a,"Exams");
  View stale=locate(root(a),"Start 25 minute study block for "+OLD,3);tap(a,"Edit plan");AlertDialog edit=last();((EditText)locate(edit.getWindow().getDecorView(),"Exam or subject",2)).setText(NEW);click(edit.getButton(-1));
  click(stale);assertNull(ledger.snapshot(a));assertEquals(NEW,sql("select subject from plans"));assertEquals(OLD,sql("select subject from weekly"));assertEquals(OLD,sql("select subject from journal"));
  click(locate(root(a),"Start 25 minute study block for "+NEW,3));assertEquals(NEW,sql("select subject from live"));assertEquals("1",sql("select count(*) from journal"));}
 @Test public void focusReturnsToNewModeAndSelectedSubject(){a.navigate("focus");idle();away();tap(b,"Pomodoro");select(b,NEW,true);back();
  View mode=locate(root(a),"Pomodoro",0);assertTrue("visible choice matches saved mode",mode.isSelected());
  locate(root(a),"Subject · "+NEW,0);tap(a,"Start Pomodoro");assertEquals(NEW,sql("select subject from live"));assertEquals("Pomodoro",sql("select mode from live"));}
 @Test public void focusRepeatLastIsLatestCommittedSession(){a.navigate("focus");idle();change();tap(b,"Start 45 min");String previous=sql("select id from live");
  ledger.end(b);b.navigate("today");idle();select(b,"Next draft",true);back();
  click(locate(root(a),"Repeat last · "+NEW,1));assertEquals(NEW,sql("select subject from live"));assertEquals("2700000",sql("select work from live"));assertNotEquals(previous,sql("select id from live"));assertEquals(previous,sql("select id from journal"));}
 @Test public void oldTimingEditorCannotChangeModeChosenElsewhere(){a.navigate("focus");idle();tap(a,"Edit exact minutes · 25");AlertDialog timing=last();
  away();tap(b,"Pomodoro");select(b,NEW,true);back();click(timing.getButton(-1));
  assertEquals("Pomodoro",prefs(a).getString("draft_mode",""));tap(a,"Start Pomodoro");assertEquals(NEW,sql("select subject from live"));assertEquals("Pomodoro",sql("select mode from live"));}
}
