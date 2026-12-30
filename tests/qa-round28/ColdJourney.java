import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ColdJourney {
  Application app; MainActivity a; ActivityController<MainActivity> ac;
  final SessionStore store=SessionStore.INSTANCE;
  final Path dir=Path.of(System.getProperty("qa.fixture"));
  final String stage=System.getProperty("qa.stage");
  final String dbName="study_ledger_v1.db", subject="Magnetism";
  void idle(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
  void open(){ac=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ac.get();idle(0);}
  TextView find(View v,String label,boolean contains){
    if(v.getVisibility()!=View.VISIBLE)return null;
    if(v instanceof TextView){String s=((TextView)v).getText().toString();if(contains?s.contains(label):s.equals(label))return (TextView)v;}
    if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
      TextView found=find(((ViewGroup)v).getChildAt(i),label,contains);if(found!=null)return found;}
    return null;
  }
  View root(){return a.getWindow().getDecorView();}
  void click(String label){View v=find(root(),label,false);assertNotNull(label,v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.isEnabled());assertTrue(v.performClick());idle(0);}
  void visible(String label){assertNotNull(label,find(root(),label,false));}
  void dispatchVisibility(View v){
    if(v.getVisibility()!=View.VISIBLE)return;
    v.onVisibilityAggregated(true);
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)dispatchVisibility(g.getChildAt(i));}
  }
  // Robolectric does not supply the compositor's window visibility transition.
  void visibleWindow(){
    View decor=root();decor.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(640,View.MeasureSpec.EXACTLY));
    decor.layout(0,0,360,640);ac.windowFocusChanged(true);
    Object attach=org.robolectric.util.ReflectionHelpers.getField(decor,"mAttachInfo");assertNotNull(attach);
    org.robolectric.util.ReflectionHelpers.setField(attach,"mWindowVisibility",View.VISIBLE);dispatchVisibility(decor);idle(0);
  }
  void grant(boolean on){Settings.Secure.putString(app.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    on?new ComponentName(app,GuardService.class).flattenToString():"");}
  long num(String k)throws Exception{return Long.parseLong(Files.readString(dir.resolve(k)));}
  String sid()throws Exception{return Files.readString(dir.resolve("id"));}
  // Snapshot a quiescent, synthetic ledger only. Consumers start as brand-new JVMs.
  void capture(String name)throws Exception{
    Path db=app.getDatabasePath(dbName).toPath();
    try(SQLiteDatabase c=SQLiteDatabase.openDatabase(db.toString(),null,SQLiteDatabase.OPEN_READWRITE);
        Cursor row=c.rawQuery("PRAGMA wal_checkpoint(FULL)",null)){
      assertTrue(row.moveToFirst());assertEquals(0,row.getInt(0));assertEquals(row.getInt(1),row.getInt(2));}
    Files.copy(db,dir.resolve(name+".db"));
  }
  void restore(String name)throws Exception{
    Path db=app.getDatabasePath(dbName).toPath();Files.createDirectories(db.getParent());assertFalse(Files.exists(db));
    Files.copy(dir.resolve(name+".db"),db);
  }
  void journal(String why,long ms)throws Exception{
    assertNull(store.snapshot(a));List<FocusEntry> es=store.entries(a,10,0);
    assertEquals(1,es.size());FocusEntry e=es.get(0);assertEquals(sid(),e.getId());assertEquals(why,e.getResult());assertEquals(ms,e.getStudy());
    a.navigate("insights");idle(0);click("History");AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d.isShowing());View r=d.getWindow().getDecorView();
    assertNotNull("subject in history",find(r,subject,false));
    String t=String.format(Locale.ROOT,"%02d:%02d work · %s",ms/60000,(ms/1000)%60,why);
    assertNotNull(t,find(r,t,true));d.dismiss();idle(0);
  }
  @Test public void processStep()throws Exception{
    app=RuntimeEnvironment.getApplication();
    boolean writer=stage.equals("write"),reboot=stage.equals("reboot");
    Settings.Global.putInt(app.getContentResolver(),"boot_count",reboot?8:7);
    // Recreate the same opt-in; never grant Accessibility on the host or bind a service.
    // The new JVM has no cached timer/FocusStore. Other prefs are intentionally absent.
    app.getSharedPreferences("focus_settings",0).edit().putBoolean("consented",true).putBoolean("protection_enabled",true)
      .putString("draft_subject",subject).putString("draft_mode","Pomodoro").putInt("draft_work",1)
      .putInt("draft_rest",1).putInt("draft_rounds",2).commit();
    grant(writer);
    if(writer){
      open();click("Start session");FocusSnapshot s=store.snapshot(a);assertNotNull(s);assertEquals(subject,s.getSubject());
      assertEquals("Pomodoro",s.getMode());assertEquals(2,s.getRounds());assertFalse(s.getPaused());visible("Protection · Awaiting connection");
      long origin=SystemClock.elapsedRealtime()-s.getElapsed();Files.writeString(dir.resolve("origin"),Long.toString(origin));Files.writeString(dir.resolve("id"),s.getId());
      idle(15000);ac.pause().stop();
      FocusSnapshot p=store.snapshot(app);Files.writeString(dir.resolve("saved"),Long.toString(p.getElapsed()));assertTrue(p.getElapsed()>=15000 && p.getElapsed()<16000);
      capture("live");return;
    }
    boolean finished=stage.equals("again");
    restore(finished?"finished":"live");
    long target=reboot?2000:num("origin")+(stage.equals("rest")?85000:260000);
    long now=SystemClock.elapsedRealtime();assertTrue("modeled monotonic target",target>=now);idle(target-now);
    open();
    if(stage.equals("rest")){
      click("Open session");visible("REST • 1 / 2");visible("Protection · Permission off");
      FocusSnapshot s=store.snapshot(a);assertEquals(sid(),s.getId());assertEquals(60000,s.getPhase().getStudy());
      click("Pause session");assertTrue(store.snapshot(a).getPaused());long paused=store.snapshot(a).getElapsed();
      idle(123400);assertEquals(paused,store.snapshot(a).getElapsed());click("Resume session");
      visibleWindow();idle(36000);assertEquals(2,store.snapshot(a).getPhase().getRound());visible("IN FOCUS • 2 / 2");visible("Protection · Permission off");
      idle(60000);AlertDialog receipt=ShadowAlertDialog.getLatestAlertDialog();assertTrue(receipt.isShowing());assertNotNull(find(receipt.getWindow().getDecorView(),"02:00",false));receipt.getButton(AlertDialog.BUTTON_POSITIVE).performClick();idle(0);journal("Completed",120000);return;
    }
    if(reboot){journal("Interrupted",num("saved"));return;}
    journal("Completed",120000);if(stage.equals("expired")){ac.pause().stop();capture("finished");}
  }
}
