import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.time.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;

/** Distinct clocks in one private test VM. No OS clock or user modes are changed. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class QuietClockQA {
 // The civil-time fixture is second-resolution. Use the middle of a minute so UI
 // button/looper subsecond advances cannot accidentally cross a display-minute boundary.
 static final long T=Instant.parse("2026-12-31T10:00:30Z").getEpochSecond();
 ActivityController<MainActivity> ctl; MainActivity a; android.content.Context app; AndroidQuietPort port; NotificationManager nm;
 MappedByteBuffer wall; TimeZone zone; String id, token; long up; static final long D=1500000;
 void wall(long sec){wall.putLong(0,sec);assertEquals("test epoch",sec,java.time.Instant.now().getEpochSecond());}
 void step(long m){org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(m));}
 void idle(){shadowOf(Looper.getMainLooper()).idle();}
 @Before public void setup()throws Exception{
  zone=TimeZone.getDefault();TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
  try(RandomAccessFile f=new RandomAccessFile(System.getenv("QA_WALL_SECONDS"),"rw")){
   wall=f.getChannel().map(FileChannel.MapMode.READ_WRITE,0,8);wall.order(ByteOrder.nativeOrder());}
  wall(T); app=RuntimeEnvironment.getApplication();nm=app.getSystemService(NotificationManager.class);
  shadowOf(nm).setNotificationPolicyAccessGranted(true); Settings.Global.putInt(app.getContentResolver(),Settings.Global.BOOT_COUNT,8);
  Settings.System.putString(app.getContentResolver(),Settings.System.TIME_12_24,"24");port=new AndroidQuietPort(app);port.save(null);
  ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();a.navigate("settings");idle();
 }
 void seed(){// Exercise the real settings dialog, not a preinstalled fixture rule.
  AlertDialog start=open();assertEquals("Quiet now",start.getButton(-1).getText());assertTrue(start.getButton(-1).performClick());idle();
  AlertDialog result=ShadowAlertDialog.getLatestAlertDialog();QuietRecord r=port.record();assertNotNull(msg(result),r);
  id=r.getId();token=r.getToken();up=r.getStarted();
  assertNotNull(id);assertEquals(D,r.getTargetElapsed()-up);assertEquals(T*1000+D,r.getTargetWall());
  assertNotNull(nm.getAutomaticZenRule(id));result.getButton(-1).performClick();idle();}
 @After public void done(){ctl.pause().stop().destroy();TimeZone.setDefault(zone);}
 View find(View v,String text){if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View u=find(g.getChildAt(i),text);if(u!=null)return u;}}return null;}
 AlertDialog open(){View v=find(a.getWindow().getDecorView(),"Quiet notifications");assertNotNull(v);
 while(!v.isClickable())v=(View)v.getParent();assertTrue(v.performClick());idle();return ShadowAlertDialog.getLatestAlertDialog();}
 void settingsReturn(){ctl.pause().stop().restart().start().resume().visible().windowFocusChanged(true);idle();}
 String msg(AlertDialog d){return shadowOf(d).getMessage().toString();}
 void original(){assertNotNull("Our original OS rule must still exist",nm.getAutomaticZenRule(id));assertNotNull(port.record());assertEquals(id,port.record().getId());}
 @Test public void forwardCorrectionDoesNotStopAtTwoMinutes(){seed();step(120000);wall(T+120+3600);settingsReturn();original();
  AlertDialog d=open();assertEquals("Stop quiet time",d.getButton(-1).getText());assertTrue(msg(d),msg(d).contains("11:25"));}
 @Test public void backwardCorrectionRelabelsTargetAndLeavesStopUsable(){seed();step(120000);wall(T+120-3600);settingsReturn();original();
  AlertDialog d=open();assertTrue(msg(d),msg(d).contains("09:25"));d.getButton(-1).performClick();idle();
  assertNull(nm.getAutomaticZenRule(id));assertNull(port.record());}
 @Test public void backwardCorrectionNeverProlongsActualDeadline(){seed();step(D);wall(T-3600);settingsReturn();assertNull(nm.getAutomaticZenRule(id));assertNull(port.record());}
 @Test public void changedBootDoesNotExtendQuiet(){seed();Settings.Global.putInt(app.getContentResolver(),Settings.Global.BOOT_COUNT,9);wall(T-3600);settingsReturn();
  assertNull(nm.getAutomaticZenRule(id));assertNull(port.record());}
 @Test public void normalTargetNotChanged(){seed();step(120000);wall(T+120);settingsReturn();original();AlertDialog d=open();assertTrue(msg(d),msg(d).contains("10:25"));d.dismiss();}
 @Test public void impossibleDurationRecoveredNotExtended(){seed();assertTrue(port.save(new QuietRecord(token,id,8,up,up+D*3,T*1000+D)));settingsReturn();assertNull(nm.getAutomaticZenRule(id));assertNull(port.record());}
}
