import android.app.AlertDialog;
import android.view.View;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
/** Run only the two methods here; use the exact same setup and native controls as the primary matrix. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class BackConsentQA {
 DestructiveConsentQA fixture;
 @Before public void setup(){fixture=new DestructiveConsentQA();fixture.setup();}
 @After public void clean(){fixture.cleanup();}
 void back(boolean reset){
  AlertDialog d=fixture.open(reset);View yes=d.getButton(AlertDialog.BUTTON_POSITIVE);
  d.onBackPressed();fixture.idle();assertFalse("platform Back dismissed prompt",d.isShowing());
  fixture.tap(yes);fixture.kept(true);
  AlertDialog fresh=fixture.open(false);
  fixture.tap(fresh.getButton(AlertDialog.BUTTON_POSITIVE));fixture.kept(false);
 }
 @Test public void historyBackPreservesLocalDataAndFreshConsent(){back(false);}
 @Test public void fullResetBackPreservesLocalDataAndFreshConsent(){back(true);}
}
