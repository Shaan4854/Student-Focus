import android.app.AppOpsManager;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Build;
import android.os.UserManager;
import com.shaanguard.studyfocus.UsageReader;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowUsageStatsManager;
import static org.junit.Assert.*;

/** Actual compiled app reader/Android query; simulated framework events, permission and user-unlock.
 * The launcher freezes only the short-lived test JVM's calendar at midnight UTC. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,manifest=Config.NONE)
public class MidnightFrameworkQA {
 final long day=java.time.Instant.parse("2026-12-30T00:00:00Z").toEpochMilli();
 final String appPkg="fixture.target.app", other="fixture.other.app";
 Context c;
 @Before public void setup(){
  assertEquals("isolated test JVM must be exactly at UTC midnight", day, java.time.ZonedDateTime.now().toInstant().toEpochMilli());
  c=RuntimeEnvironment.getApplication();grant(true);
  Shadows.shadowOf(c.getSystemService(UserManager.class)).setUserUnlocked(true);
 }
 void grant(boolean allow){
  Shadows.shadowOf(c.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,
    android.os.Process.myUid(),c.getPackageName(),allow?AppOpsManager.MODE_ALLOWED:AppOpsManager.MODE_IGNORED);
 }
 void ev(String pkg,String cls,long ms,int kind){
  Shadows.shadowOf(c.getSystemService(UsageStatsManager.class)).addEvent(ShadowUsageStatsManager.EventBuilder.buildEvent().setPackage(pkg).setClass(cls).setTimeStamp(day+ms).setEventType(kind).build());
 }
 Long value(){return UsageReader.INSTANCE.usedTodayMs(c,appPkg);}
 @Test public void ongoingTargetProvesZeroAfterDayReset(){
  ev(appPkg,"Player",-120000,1); assertEquals("a known target must open the next day's budget",Long.valueOf(0),value());
  assertNull("zero budget is not chart activity",UsageReader.INSTANCE.today(c));
 }
 @Test public void closedActivityDoesNotProveZero(){ev(appPkg,"Player",-120000,1);ev(appPkg,"Player",-3,2);assertNull(value());}
 @Test public void preMidnightKeyguardDoesNotProveZero(){ev(appPkg,"Player",-120000,1);ev("android","System",-1,17);assertNull(value());}
 @Test public void noOrUnrelatedEventsDoNotProveZero(){assertNull(value());ev(other,"Page",-10000,1);assertNull(value());}
 @Test public void permissionAndLockedUserStayUnknown(){
  ev(appPkg,"Player",-120000,1);grant(false);assertNull(value());grant(true);
  Shadows.shadowOf(c.getSystemService(UserManager.class)).setUserUnlocked(false);assertNull(value());
 }
}
