import android.app.AppOpsManager;
import android.app.usage.*;
import android.content.Context;
import android.os.*;
import com.shaanguard.studyfocus.GuardUsageState;
import com.shaanguard.studyfocus.UsageReader;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.time.*;
import static org.junit.Assert.*;
/** Android simulation only. AppOps and event source are Robolectric shadows, never system grants or actual app records. */
@RunWith(RobolectricTestRunner.class) @Config(sdk={30,35})
public class FrameworkUsageQA {
 private final String target="fixture.example.selected",other="fixture.example.unselected";
 Context app(){return RuntimeEnvironment.getApplication();}
 void check(boolean ok,String what){assertTrue(what,ok);System.out.println("FRAMEWORK-USAGE API"+Build.VERSION.SDK_INT+" PASS "+what);}
 void grant(boolean allowed){Shadows.shadowOf(app().getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),app().getPackageName(),allowed?AppOpsManager.MODE_ALLOWED:AppOpsManager.MODE_IGNORED);}
 void event(String p,long time,int type){Shadows.shadowOf(app().getSystemService(UsageStatsManager.class)).addEvent(p,time,type);}
 @Test public void eventSamples(){
  ZonedDateTime current=ZonedDateTime.now();
  long now=current.toInstant().toEpochMilli();
  // Actual app's usage reader queries the actual framework method; event store is only a shadow.
  check(now-current.toLocalDate().atStartOfDay(current.getZone()).toInstant().toEpochMilli()>60_000L,"fixture is at least one minute after local midnight");
  grant(false);check(UsageReader.INSTANCE.usedTodayMs(app(),target)==null,"no simulated permission yields unknown");
  grant(true);Shadows.shadowOf(app().getSystemService(UserManager.class)).setUserUnlocked(false);
  check(UsageReader.INSTANCE.usedTodayMs(app(),target)==null,"locked user yields unknown");
  Shadows.shadowOf(app().getSystemService(UserManager.class)).setUserUnlocked(true);
  event(other,now-50000,1); event(other,now-49000,2);
  check(UsageReader.INSTANCE.usedTodayMs(app(),target)==null,"occupied other app does not imply selected usage zero");
  event(target,now-47000,2);
  check(UsageReader.INSTANCE.usedTodayMs(app(),target)==null,"unpaired selected PAUSE cannot prove zero");
  event(target,now-40000,1);event(target,now-25000,2);
  check(Long.valueOf(15000).equals(UsageReader.INSTANCE.usedTodayMs(app(),target)),"known selected interval 15000ms excludes unrelated use");
  grant(false);check(UsageReader.INSTANCE.usedTodayMs(app(),target)==null,"revoking simulated access does not reuse history");
 }
 @Test public void generationsAndOneRetry(){
  GuardUsageState s=new GuardUsageState();LocalDate d=LocalDate.of(2026,12,29);long base=123456789;
  Long a=s.request(d,true,base,false,1000);check(a!=null,"new eligible interval requests one sample");
  check(s.request(d,true,base,true,9000)==null,"an in-flight sample does not create concurrent retries");
  check(s.accept(a,2000,null),"first unknown accepted as unknown");
  check(s.estimate(6000)==null,"unknown never fabricates elapsed usage");
  check(s.request(d,true,base,false,9000)==null,"timer/callback cannot consume retry");
  check(s.request(d,true,base,true,2499)==null,"rapid eligible transition cannot consume retry");
  Long b=s.request(d,true,base,true,2500);check(b!=null&&!a.equals(b),"new generation on qualified later event once");
  check(!s.accept(a,2600,123L),"stale reply cannot replace current sample");
  check(s.accept(b,2600,900L)&&Long.valueOf(1000L).equals(s.estimate(2700)), "known sample projects only foreground tick");
  check(s.request(d,true,base,true,30000)==null,"known result produces no repeated query");
  Long c=s.request(d,true,base+3600000,true,31000);check(c!=null&&!c.equals(b)&&s.estimate(31000)==null,"same civil day with changed midnight invalidates estimate");
  s.request(d,false,base+3600000,false,31200);check(!s.accept(c,31200,12L)&&s.estimate(31200)==null,"revocation rejects in-flight callback");
  Long e=s.request(d.plusDays(1),true,base+86400000,false,40000);check(e!=null&&s.accept(e,41000,Long.MAX_VALUE-1),"new day fresh sample");
  check(Long.valueOf(Long.MAX_VALUE).equals(s.estimate(Long.MAX_VALUE)),"estimate saturates without overflow");
 }
}
