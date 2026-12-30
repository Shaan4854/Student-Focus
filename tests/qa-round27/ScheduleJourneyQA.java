import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.KeyguardManager;
import android.content.Intent;
import android.os.PowerManager;
import android.view.View;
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

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "en-rUS-w360dp-h640dp-port-mdpi", shadows = {WindowReturnQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ScheduleJourneyQA {
  WindowReturnQA f = new WindowReturnQA();
  TimeZone original; MappedByteBuffer clock;
  static final String APP=WindowReturnQA.APP, OTHER=WindowReturnQA.OTHER;
  static final WindowReturnQA.Page NONE=WindowReturnQA.Page.NO_BAR;
  static final String PANEL=WindowReturnQA.WHOLE;
  static final String WED="2026-12-30T", THU="2026-12-31T";
  void wall(String utc) {
    long s=Instant.parse(utc+"Z").getEpochSecond(); clock.putLong(0,s);
    assertEquals("test JVM epoch",s,Instant.now().getEpochSecond());
  }
  void zone(String id) {
    TimeZone.setDefault(TimeZone.getTimeZone(id));
    assertEquals("test JVM zone",id,ZoneId.systemDefault().getId());
  }
  @Before public void setUp() throws Exception {
    original=TimeZone.getDefault();
    try (RandomAccessFile fd=new RandomAccessFile(System.getenv("QA_WALL_SECONDS"),"rw")) {
      clock=fd.getChannel().map(FileChannel.MapMode.READ_WRITE,0,8);
      clock.order(ByteOrder.nativeOrder());
    }
    zone("UTC");wall(WED+"09:59:58");f.setup();
  }
  @After public void tearDown() {try {f.end();} finally {TimeZone.setDefault(original);} }
  void rule(int from,int until,int mask) throws Exception {
    f.store.clearRules();
    f.store.saveRule(new Rule(0, APP,"Fixture","BLOCK",30,10,from,until,mask,true,false,""));
    f.idle();f.flush();f.flush();
  }
  void enter() throws Exception {f.entry(APP,NONE);}
  void broadcast(String action) throws Exception {
    f.svc.sendBroadcast(new Intent(action).setPackage(f.svc.getPackageName()));
    f.idle(); f.flush();
  }
  void awake(boolean on) {shadowOf(f.svc.getSystemService(PowerManager.class)).setIsInteractive(on);}
  void lock(boolean on){shadowOf(f.svc.getSystemService(KeyguardManager.class)).setKeyguardLocked(on);}

  @Test public void opensAndClosesAtMinuteBoundariesWithoutNewWindowEvent() throws Exception {
    rule(600,601,4);enter();f.absent();
    wall(WED+"09:59:59");f.advance(1000);f.absent();
    wall(WED+"10:00:00");f.advance(1000);View v=f.shown(PANEL);f.count(1);
    wall(WED+"10:00:59");f.advance(59000);assertSame(v,f.shown(PANEL));
    wall(WED+"10:01:00");f.advance(1000);f.detached(v);f.count(1);
  }
  @Test public void lateCallbackSkipsExpiredOneMinuteBlockWithoutFalseIntervention() throws Exception {
    rule(600,601,4);enter();f.absent();
    int proofs=WindowReturnQA.windowsReads;wall(WED+"10:04:00");f.advance(2000);
    assertTrue("late deadline must re-prove, not merely disappear",WindowReturnQA.windowsReads>proofs);f.absent();f.count(0);
  }
  @Test public void clockJumpsBackAcrossStartAndForwardPastEnd() throws Exception {
    wall(WED+"10:00:20");rule(600,601,4);enter();View v=f.shown(PANEL);
    wall(WED+"09:59:57");broadcast(Intent.ACTION_TIME_CHANGED);f.detached(v);
    wall(WED+"10:00:00");f.advance(3000);View again=f.shown(PANEL);
    wall(WED+"10:03:00");broadcast(Intent.ACTION_TIME_CHANGED);f.detached(again);f.count(2);
  }
  @Test public void timezoneChangesCanEnterAndLeaveRuleWithoutNewAppEntry() throws Exception {
    wall(WED+"10:15:00");rule(15*60+40,16*60,4);enter();f.absent();
    zone("Asia/Kolkata");broadcast(Intent.ACTION_TIMEZONE_CHANGED);View v=f.shown(PANEL);
    zone("UTC");broadcast(Intent.ACTION_TIMEZONE_CHANGED);f.detached(v);f.count(1);
  }
  @Test public void overnightUsesStartDayAcrossLockAndUnlock() throws Exception {
    wall(WED+"23:59:58");rule(23*60,2,4);enter();View old=f.shown(PANEL);
    awake(false);lock(true);broadcast(Intent.ACTION_SCREEN_OFF);f.detached(old);
    int reads=WindowReturnQA.windowsReads;
    wall(THU+"00:01:00");broadcast(Intent.ACTION_DATE_CHANGED);f.absent();
    awake(true);broadcast(Intent.ACTION_SCREEN_ON);f.absent();
    assertEquals("no window proof while asleep/locked",reads,WindowReturnQA.windowsReads);
    lock(false);broadcast(Intent.ACTION_USER_PRESENT);View restored=f.shown(PANEL);
    wall(THU+"00:02:00");f.advance(60000);f.detached(restored);
  }
  @Test public void expiryWhileAsleepDoesNotBlockOnWake() throws Exception {
    wall(WED+"10:00:12");rule(600,601,4);enter();View v=f.shown(PANEL);
    awake(false);broadcast(Intent.ACTION_SCREEN_OFF);f.detached(v);
    int reads=WindowReturnQA.windowsReads;wall(WED+"10:02:00");f.advance(108000);
    assertEquals(reads,WindowReturnQA.windowsReads);
    awake(true);broadcast(Intent.ACTION_SCREEN_ON);f.absent();f.count(1);
  }
  @Test public void differentForegroundAtDeadlineIsNotInterrupted() throws Exception {
    rule(600,601,4);enter();WindowReturnQA.state(OTHER,WindowReturnQA.Shape.FULL,NONE);
    wall(WED+"10:00:00");f.advance(2000);f.absent();f.advance(500);f.count(0);
    enter();f.shown(PANEL);f.tap(WindowReturnQA.PAUSE);
    broadcast(Intent.ACTION_TIME_CHANGED);f.absent();f.count(1);
  }

  @Test public void bothCopiesOfFallBackHourEnforceTheirOwnInterval() throws Exception {
    // At 06:00 UTC New York rolls from 01:59 EDT to 01:00 EST.
    String d="2026-11-01T";
    zone("America/New_York");wall(d+"04:59:59");rule(60,90,64);enter();f.absent();
    wall(d+"05:00:00");f.advance(1000);View early=f.shown(PANEL);
    wall(d+"05:30:00");f.advance(1800000);f.detached(early);
    wall(d+"06:00:00");f.advance(1800000);View late=f.shown(PANEL);
    wall(d+"06:30:00");f.advance(1800000);f.detached(late);f.count(2);
  }
}
