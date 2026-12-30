import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.AppOpsManager;
import android.app.usage.UsageStatsManager;
import android.os.UserManager;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import com.shaanguard.studyfocus.Rule;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.time.*;
import java.util.TimeZone;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowUsageStatsManager;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "en-rUS-w360dp-h640dp-port-mdpi", shadows = {WindowReturnQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class LimitJourneyQA {
  final WindowReturnQA f = new WindowReturnQA();
  static final long BASE=Instant.parse("2026-12-30T10:00:00Z").toEpochMilli();
  static final String APP=WindowReturnQA.APP, OTHER=WindowReturnQA.OTHER, LIMIT="Your daily limit is up.";
  TimeZone original; MappedByteBuffer clock;
  long id;
  void wall(long delta) {
    assertEquals(0,delta%1000);
    clock.putLong(0,(BASE+delta)/1000); assertEquals(BASE+delta,Instant.now().toEpochMilli());
  }
  @Before public void setup() throws Exception {
    original=TimeZone.getDefault(); TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    try(RandomAccessFile file=new RandomAccessFile(System.getenv("QA_WALL_SECONDS"),"rw")){
      clock=file.getChannel().map(FileChannel.MapMode.READ_WRITE,0,8); clock.order(ByteOrder.nativeOrder());
    }
    wall(0); f.setup(); f.store.clearRules(); edit(1,true);
    shadowOf(f.svc.getSystemService(UserManager.class)).setUserUnlocked(true);access(true);
  }
  @After public void finish(){try{f.end();}finally{TimeZone.setDefault(original);}}
  void settle() throws Exception {f.idle(); f.flush(); f.flush(); f.flush();}
  void edit(int minutes, boolean enabled) throws Exception {
    id=f.store.saveRule(new Rule(id,APP,"Fixture","LIMIT",minutes,10,0,0,127,enabled,false,""));settle();
  }
  void access(boolean allowed) throws Exception {
    shadowOf(f.svc.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),f.svc.getPackageName(),allowed?AppOpsManager.MODE_ALLOWED:AppOpsManager.MODE_IGNORED);
    settle();
  }
  void record(String pkg,int type,long offset) {
    shadowOf(f.svc.getSystemService(UsageStatsManager.class)).addEvent(ShadowUsageStatsManager.EventBuilder.buildEvent()
      .setPackage(pkg).setClass("Page").setTimeStamp(BASE+offset).setEventType(type).build());
  }
  void enter(String pkg) throws Exception {f.entry(pkg,WindowReturnQA.Page.NO_BAR);settle();}
  @Test public void sixtySecondThresholdWhileTargetStaysOpen() throws Exception {
    record(APP,1,-58000); enter(APP);f.absent();
    f.advance(1999);f.absent();
    wall(2000);f.advance(1); f.shown(LIMIT); f.count(1);
    f.tap(WindowReturnQA.PAUSE); enter(APP);f.absent();f.count(1);
  }
  @Test public void raisingLoweringAndDisablingRuleRefreshCurrentApp() throws Exception {
    record(APP,1,-80000);enter(APP);View old=f.shown(LIMIT);
    edit(2,true);f.detached(old);edit(1,true);View next=f.shown(LIMIT);
    assertNotSame(old,next);edit(1,false);f.detached(next);f.count(2);
  }
  @Test public void revokeDropsPanelAndRegrantRechecksUsage() throws Exception {
    record(APP,1,-75000);enter(APP);View old=f.shown(LIMIT);
    access(false);f.detached(old);enter(APP);f.absent();
    access(true);f.shown(LIMIT);f.count(2);
  }
  @Test public void unknownUsageDoesNotBecomeTimeAndLaterEvidenceCanRecover() throws Exception {
    record(OTHER,1,-90000); record(APP,2,-30000);enter(APP);f.absent();
    wall(61000);f.advance(61000);f.absent();f.count(0);
    record(APP,1,100); f.change(android.view.accessibility.AccessibilityEvent.WINDOWS_CHANGE_ACTIVE);settle();
    f.shown(LIMIT);f.count(1);
  }
  @Test public void changedForegroundWhileDeadlinePendingDoesNotBlockNeutralApp() throws Exception {
    record(APP,1,-58000);enter(APP);f.absent();
    WindowReturnQA.state(OTHER,WindowReturnQA.Shape.FULL,WindowReturnQA.Page.NO_BAR);
    wall(3000);f.advance(3000);f.absent();f.count(0);
    enter(APP);f.shown(LIMIT);f.count(1);
  }
  @Test public void appLimitDoesNotNeedlesslyDisableIndependentWholeAppRule() throws Exception {
    record(APP,1,-80000);enter(APP);f.shown(LIMIT);
    access(false);f.absent();
    f.store.saveRule(new Rule(0,APP,"Fixture","BLOCK",1,10,0,0,127,true,false,""));settle();
    f.shown(WindowReturnQA.WHOLE);f.tap(WindowReturnQA.HOME);
  }
}
