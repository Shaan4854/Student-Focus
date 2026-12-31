import android.app.AlertDialog;import android.view.View;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.RobolectricTestRunner;import org.robolectric.annotation.*;import static org.junit.Assert.*;
/** StrictFocus.PREF, not the separate reflection toggle, activates these two voluntary exits. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class StrictTimerExitQA {
 TimerDecisionQA x;@Before public void setup(){x=new TimerDecisionQA();x.setup();assertTrue(x.f.getPrefs().edit().putBoolean("strict_focus",true).commit());assertFalse(x.f.getPrefs().getBoolean("reflect",false));}
 @After public void close(){x.cleanup();}
 @Test public void freshStrictPauseAvailableWithoutWaiting(){AlertDialog d=x.open(true);assertFalse(d.getButton(-1).isEnabled());assertEquals("Pause now",d.getButton(-3).getText().toString());x.tap(d.getButton(-3));x.active(true);}
 @Test public void realBackWithdrawsButCannotTrapStudent(){AlertDialog d=x.open(false);View old=d.getButton(-3);d.onBackPressed();x.idle();assertFalse(d.isShowing());x.tap(old);x.active(false);AlertDialog fresh=x.open(false);assertFalse(fresh.getButton(-1).isEnabled());assertEquals("Save now",fresh.getButton(-3).getText().toString());x.tap(fresh.getButton(-3));x.saved();}
}
