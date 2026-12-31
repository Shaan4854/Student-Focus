import android.app.*;import android.content.*;import android.net.Uri;import android.os.*;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import java.io.*;import java.lang.reflect.Method;import java.nio.charset.StandardCharsets;import java.time.*;import java.util.concurrent.*;
import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;import org.robolectric.shadows.*;import static org.junit.Assert.*;
/** Real Insights controls/Activity result route/native SQLite, a fake external SAF destination. No device user files. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class ExportPickerJourneyQA {
 Application app;MainActivity a;ActivityController<MainActivity> ctl;SessionStore s=SessionStore.INSTANCE;
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 @Before public void setup(){app=RuntimeEnvironment.getApplication();ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();
  assertEquals(System.getProperty("timer.qa.locale").substring(0,2),a.getResources().getConfiguration().getLocales().get(0).getLanguage());
  s.clearAll(app);assertTrue(s.start(app,"Stopwatch","Finished 🪐",25,5,1));ShadowSystemClock.advanceBy(Duration.ofSeconds(3));s.end(app);
  s.addPlan(app,"Exam fixture",LocalDate.now().plusDays(4),40);s.addBlock(app,"Slot fixture",2,650,35);assertTrue(s.start(app,"Countdown","Private live",25,5,1));
  app.getSharedPreferences("focus_settings",0).edit().putString("private_fixture","Private preference").commit();
  a.navigate("insights");idle();assertNotNull(button());}
 @After public void done(){try{ctl.pause().stop().destroy();}catch(RuntimeException ignored){}}
 View find(View node){if(node instanceof Button && "Export study records".contentEquals(((Button)node).getText()))return node;
  if(node instanceof ViewGroup){ViewGroup g=(ViewGroup)node;for(int i=0;i<g.getChildCount();i++){View v=find(g.getChildAt(i));if(v!=null)return v;}}return null;}
 View button(){return find(a.getWindow().getDecorView());}
 ShadowActivity.IntentForResult next(MainActivity owner){return Shadows.shadowOf((Activity)owner).getNextStartedActivityForResult();}
 void click(View v){assertNotNull(v);assertTrue(v.performClick());}
 ShadowActivity.IntentForResult checkOne(MainActivity owner){ShadowActivity.IntentForResult p=next(owner);assertNotNull("one real picker request",p);assertEquals(FocusPages.EXPORT_REQUEST,p.requestCode);
  assertEquals(Intent.ACTION_CREATE_DOCUMENT,p.intent.getAction());assertEquals("application/json",p.intent.getType());assertTrue(p.intent.hasCategory(Intent.CATEGORY_OPENABLE));assertEquals("Study-Focus-"+LocalDate.now()+".json",p.intent.getStringExtra(Intent.EXTRA_TITLE));assertNull("unexpected second picker launch",next(owner));return p;}
 void records(){assertEquals(1,s.entries(app,100,0).size());assertEquals(1,s.timetable(app).size());assertEquals(1,s.plans(app).size());assertEquals("Private live",s.snapshot(app).getSubject());}
 void result(MainActivity current,int request,int code,Intent data)throws Exception {
  // The shadow does not launch a real external Activity. Deliver Android's documented result callback explicitly.
  Method m=MainActivity.class.getDeclaredMethod("onActivityResult",int.class,int.class,Intent.class);m.setAccessible(true);m.invoke(current,request,code,data);idle();}
 static class Dest extends ByteArrayOutputStream {CountDownLatch closed=new CountDownLatch(1);public synchronized void close()throws IOException{super.close();closed.countDown();}}
 Dest destination(Uri u){Dest d=new Dest();Shadows.shadowOf(app.getContentResolver()).registerOutputStream(u,d);return d;}
 void success(int req)throws Exception{Uri u=Uri.parse("content://qa.destination/study");Dest d=destination(u);result(a,req,Activity.RESULT_OK,new Intent().setData(u));
  assertTrue("destination closed",d.closed.await(5,TimeUnit.SECONDS));JSONObject json=new JSONObject(d.toString(StandardCharsets.UTF_8));
  assertEquals("study-focus-ledger-v2",json.getString("format"));assertEquals(1,json.getJSONArray("sessions").length());assertEquals("Finished 🪐",json.getJSONArray("sessions").getJSONObject(0).getString("subject"));assertEquals(3000L,json.getJSONArray("sessions").getJSONObject(0).getLong("work_timer_ms"));assertEquals(1,json.getJSONArray("exam_plans").length());assertEquals(1,json.getJSONArray("weekly_blocks").length());
  assertFalse(json.toString().contains("Private live"));assertFalse(json.toString().contains("Private preference"));records();}
 @Test public void twoActivationsBeforeSystemPauseProduceOnePicker(){View b=button();Handler h=new Handler(Looper.getMainLooper());h.post(()->click(b));h.post(()->click(b));idle();checkOne(a);records();}
 @Test public void detachedInsightsControlCannotOpenExternalPicker(){View old=button();a.navigate("today");idle();assertFalse(old.isAttachedToWindow());click(old);assertNull("detached action launched picker",next(a));a.navigate("insights");idle();click(button());checkOne(a);}
 @Test public void stoppedActivityCannotLaunchButResumedStudentCan(){View b=button();ctl.pause().stop();click(b);assertNull("stopped activity launched picker",next(a));ctl.restart().start().resume().visible().windowFocusChanged(true);idle();click(button());checkOne(a);}
 @Test public void cancellationWithUriKeepsLocalRecordsAndAllowsFreshExport()throws Exception{click(button());int req=checkOne(a).requestCode;Uri no=Uri.parse("content://qa.destination/cancel");Dest d=destination(no);
  ctl.pause();result(a,req,Activity.RESULT_CANCELED,new Intent().setData(no));ctl.resume().visible().windowFocusChanged(true);idle();assertEquals(0,d.size());assertEquals(1,d.closed.getCount());records();
  click(button());success(checkOne(a).requestCode);assertEquals(0,d.size());}
 @Test public void restoredOwnerAcceptsChosenFileWithoutReopeningPicker()throws Exception{click(button());int req=checkOne(a).requestCode;ctl.recreate().windowFocusChanged(true);a=ctl.get();idle();assertNull(next(a));success(req);assertNull(next(a));}
 @Test public void missingResultDataDoesNotLeaveExportButtonStuck()throws Exception{click(button());int req=checkOne(a).requestCode;result(a,req,Activity.RESULT_OK,null);records();click(button());checkOne(a);}
 @Test public void interruptedPickerDoesNotDisableNextForegroundVisit(){click(button());checkOne(a);ctl.pause().stop();ctl.restart().start().resume().visible().windowFocusChanged(true);idle();click(button());checkOne(a);records();}
}
