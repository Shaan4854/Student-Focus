import android.accessibilityservice.*;
import android.app.*;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.view.*;
import android.view.accessibility.*;
import com.shaanguard.studyfocus.*;
import java.lang.reflect.Method;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** Only the system binding and app/window data are modeled. The app's service, rule editor,
 * Settings, local storage, queue, subscription mask and view attachment are exercised. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={WebConsentLifecycleQA.CountingBinder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class WebConsentLifecycleQA {
  @Implements(AccessibilityService.class)
  public static class CountingBinder extends WebRulesJourneyQA.Binder {
    static int proves;
    @Override @Implementation protected List<AccessibilityWindowInfo> getWindows(){proves++;return super.getWindows();}
  }
  final WebRulesJourneyQA w=new WebRulesJourneyQA();
  final WebRulesJourneyQA.App ch=WebRulesJourneyQA.App.CH, edge=WebRulesJourneyQA.App.EDGE;
  final WebRulesJourneyQA.Page bar=WebRulesJourneyQA.Page.BAR, edit=WebRulesJourneyQA.Page.EDIT;
  final String hit="https://blocked.example/play",plain="https://school.example/read";
  static final int CONTENT=AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED;
  static final int WATCH=CONTENT|AccessibilityEvent.TYPE_VIEW_SELECTED;
  long rid; String grant;
  @Before public void setup()throws Exception {
    CountingBinder.proves=0; w.setup(); rid=w.save(ch,WebRulesJourneyQA.DENY,"blocked.example");
    grant=Settings.Secure.getString(w.f.g.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
    w.a.navigate("settings");w.settle();
  }
  @After public void end(){w.end();}
  void press(String label)throws Exception{w.press(w.f.text(w.a.getWindow().getDecorView(),label));}
  void watch(boolean active){assertEquals(active?WATCH:0,WebRulesJourneyQA.info.eventTypes & WATCH);}
  void data(){assertEquals(1,w.f.store.rules().size());assertEquals(rid,w.f.store.rules().get(0).getId());assertTrue(w.f.store.rules().get(0).getEnabled());assertEquals("blocked.example",w.f.store.rules().get(0).getTarget());assertEquals(grant,Settings.Secure.getString(w.f.g.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES));}
  void present(WebRulesJourneyQA.App a,WebRulesJourneyQA.Page p,String addr){WebRulesJourneyQA.front=a;WebRulesJourneyQA.page=p;WebRulesJourneyQA.address=addr;}
  void queue(WebRulesJourneyQA.App a,WebRulesJourneyQA.Page p,String addr) {
    present(a,p,addr); AccessibilityEvent ev=AccessibilityEvent.obtain(CONTENT);ev.setPackageName(a.pkg);w.f.g.onAccessibilityEvent(ev);w.f.idle();
  }
  void drain()throws Exception{w.f.advance(1200);w.settle();}
  void off()throws Exception{press("Turn protection off");assertFalse(w.f.store.getPrefs().getBoolean("protection_enabled",true));watch(false);}
  void on()throws Exception{press("Turn protection on");assertTrue(w.f.store.getPrefs().getBoolean("protection_enabled",false));}
  void unbind()throws Exception{w.f.g.onUnbind(new Intent());w.settle();assertFalse(GuardService.Companion.getConnected());watch(false);}
  void bind()throws Exception{Method m=GuardService.class.getDeclaredMethod("onServiceConnected");m.setAccessible(true);m.invoke(w.f.g);w.settle();assertTrue(GuardService.Companion.getConnected());}
  void quiet(int reads,int stops)throws Exception{w.f.absent();watch(false);assertEquals("no window proof after release",reads,CountingBinder.proves);w.f.checkCount(stops);data();}
  @Test public void masterOffCancelsPendingSameTabInspection()throws Exception {
    w.enter(ch,bar,plain);watch(true);int reads=CountingBinder.proves;assertTrue(reads>0);
    queue(ch,bar,hit);assertEquals(reads,CountingBinder.proves);off();drain();quiet(reads,0);
    queue(ch,bar,hit);drain();quiet(reads,0);
  }
  @Test public void voluntaryReenableUsesFreshAddressNotOldBlockedPage()throws Exception{
    w.enter(ch,bar,hit);View old=w.visible(ch);off();w.released(old);
    int reads=CountingBinder.proves;queue(ch,bar,plain);drain();quiet(reads,1);
    on();watch(true);w.f.absent();assertTrue(CountingBinder.proves>reads);
    w.change(ch,bar,hit);assertNotSame(old,w.visible(ch));w.f.checkCount(2);data();
  }
  @Test public void explicitPauseSurvivesDisconnectAndReturn()throws Exception{
    w.enter(ch,bar,hit);View old=w.visible(ch);press("Pause for 15 minutes");w.released(old);assertTrue(w.f.store.getPrefs().getLong("pause_until_wall",0)>System.currentTimeMillis());
    unbind();int reads=CountingBinder.proves;bind();queue(ch,bar,hit);drain();quiet(reads,1);
    press("Resume now");w.visible(ch);watch(true);w.f.checkCount(2);data();
  }
  @Test public void unbindCancelsDelayedEvaluationAndMasterOnIsNotSystemRebind()throws Exception{
    w.enter(ch,bar,plain);queue(ch,bar,hit);unbind();int reads=CountingBinder.proves;
    drain();quiet(reads,0);off();on();queue(ch,bar,hit);drain();quiet(reads,0);
    bind();w.visible(ch);watch(true);w.f.checkCount(1);data();
  }
  @Test public void localOffStillAppliesAfterSystemServiceReturns()throws Exception{
    w.enter(ch,bar,hit);View old=w.visible(ch);unbind();w.released(old);int reads=CountingBinder.proves;
    off();bind();queue(ch,bar,hit);drain();quiet(reads,1);
    on();assertNotSame(old,w.visible(ch));w.f.checkCount(2);data();
  }
  @Test public void rebindToUnconfiguredBrowserCannotBorrowPriorMatch()throws Exception{
    w.enter(ch,bar,hit);View old=w.visible(ch);unbind();w.released(old);present(edge,bar,hit);bind();
    int reads=CountingBinder.proves;queue(edge,bar,hit);drain();quiet(reads,1);
    w.enter(ch,bar,hit);w.visible(ch);w.f.checkCount(2);data();
  }
  @Test public void rebindDuringAddressEditFailsOpenUntilDisplayedHostProven()throws Exception{
    w.enter(ch,bar,hit);View old=w.visible(ch);unbind();w.released(old);present(ch,edit,hit);bind();watch(true);
    w.f.absent();w.f.checkCount(1);w.change(ch,bar,plain);w.f.absent();w.change(ch,bar,hit);w.visible(ch);w.f.checkCount(2);data();
  }
}
