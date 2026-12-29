import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import java.lang.reflect.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,qualifiers="w360dp-h720dp-port-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class PauseFrameworkQA {
  static final long M=60000L;
  SharedPreferences prefs;
  Context ctx;
  @Before public void setup(){ctx=RuntimeEnvironment.getApplication();prefs=FocusStore.Companion.get(ctx).getPrefs();prefs.edit().clear().commit();}
  private static View find(View v,String label){
    if(v instanceof TextView && label.contentEquals(((TextView)v).getText()))return v;
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View found=find(g.getChildAt(i),label);if(found!=null)return found;}}
    return null;
  }
  static void layout(MainActivity a){Shadows.shadowOf(Looper.getMainLooper()).idle();View root=a.getWindow().getDecorView();
    int x=View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),y=View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY);root.measure(x,y);root.layout(0,0,360,720);}
  static void click(MainActivity a,String label){layout(a);View v=find(a.getWindow().getDecorView(),label);assertNotNull(label,v);
    while(!v.isClickable()&&v.getParent() instanceof View)v=(View)v.getParent();
    assertTrue(label,v.performClick());layout(a);}
  long remaining(long wall,long uptime){return Math.max(0,GuardPause.INSTANCE.until(ctx,prefs,wall,uptime)-wall);}
  @Test public void settingsTapDiagnosticAndImmediateResume(){
    prefs.edit().putBoolean("consented",true).putBoolean("protection_enabled",true).commit();
    org.robolectric.android.controller.ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a=ctl.get();a.navigate("settings");layout(a);click(a,"Pause for 15 minutes");
    long wall=System.currentTimeMillis(),uptime=SystemClock.elapsedRealtime();
    long left=remaining(wall+3*60*M,uptime+M);assertTrue("15 min grant + forward wall",left>=14*M-2000 && left<=14*M+2000);
    assertEquals(left,remaining(wall-3*60*M,uptime+M));
    click(a,"Resume now");assertEquals(0,remaining(wall-6*60*M,uptime+2*M));
    assertEquals(0,prefs.getLong("pause_until_wall",-1));ctl.pause().stop().destroy();
  }
  @Test public void serviceRecoveryWriterAndIndependentRead() throws Exception {
    org.robolectric.android.controller.ServiceController<GuardService> ctl=Robolectric.buildService(GuardService.class).create();
    GuardService g=ctl.get();Method pause=GuardService.class.getDeclaredMethod("pause");pause.setAccessible(true);pause.invoke(g);
    long wall=System.currentTimeMillis(),up=SystemClock.elapsedRealtime();
    long rem=remaining(wall-4*60*M,up+M);assertTrue("5 min grant + backward wall",rem>=4*M-2000 && rem<=4*M+2000);
    assertEquals(rem,remaining(wall+4*60*M,up+M));assertEquals(0,remaining(wall-4*60*M,up+5*M+2000));
    assertEquals(0,remaining(wall-24*60*M,up+6*M));ctl.destroy();
  }
}
