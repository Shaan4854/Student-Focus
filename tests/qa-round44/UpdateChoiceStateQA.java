import android.app.*;
import android.os.*;
import android.widget.*;
import android.content.*;
import android.view.View;
import com.shaanguard.studyfocus.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** Two actual Settings trees, using R25's strictly in-memory release transport. No external activity is launched. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class UpdateChoiceStateQA {
 final UpdateConsentJourneyQA h=new UpdateConsentJourneyQA();
 ActivityController<MainActivity> second;
 @BeforeClass public static void transport(){UpdateConsentJourneyQA.installInMemoryTransport();}
 @Before public void setUp()throws Exception{h.setup();}
 @After public void cleanup()throws Exception{if(second!=null){second.pause().stop().destroy();second=null;}h.tear();}
 void seedRecentCheck(){h.prefs.edit().putLong("updates_last_attempt_ms",System.currentTimeMillis()).commit();}
 boolean saved(){return h.prefs.getBoolean(UpdateChecker.OPT_IN,false);}
 Switch sw(MainActivity a){return (Switch)h.find(a.getWindow().getDecorView(),"Automatic update checks");}
 void prompt(MainActivity a){h.tap(sw(a));h.idle();}
 AlertDialog prompt(){return h.dialog("Enable optional update checks?");}
 void grant(MainActivity a){prompt(a);h.tap(prompt().getButton(-1));h.idle();assertTrue(saved());}
 void enterSecond(boolean stopFirst){
   if(stopFirst)h.ctl.pause().stop();
   second=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);
   second.get().navigate("settings");h.idle();
 }
 void leaveSecond(boolean restartFirst){
   second.pause().stop().destroy();second=null;
   if(restartFirst)h.ctl.restart().start().resume().visible().windowFocusChanged(true);
   h.idle();
 }
 @Test public void tappingOnBeforeConsentDoesNotAnnounceEnabled(){
   prompt(h.a);prompt();assertFalse("still no consent",saved());assertFalse("display committed state while permission pending",sw(h.a).isChecked());
 }
 @Test public void explicitApprovalAndRevocationKeepSwitchAndStorageAligned(){
   grant(h.a);assertTrue(sw(h.a).isChecked());h.tap(sw(h.a));h.idle();assertFalse(saved());assertFalse(sw(h.a).isChecked());h.none();assertEquals(0,h.wire.opens);
 }
 @Test public void cancelDoesNotEnableChecksOnReturn(){
   prompt(h.a);h.tap(prompt().getButton(-2));h.idle();h.ctl.pause().resume();h.idle();assertFalse(saved());assertFalse(sw(h.a).isChecked());assertEquals(0,h.wire.opens);
 }
 @Test public void enabledElsewhereReturnsOnAndOneTapReallyDisables(){
   seedRecentCheck();enterSecond(true);grant(second.get());leaveSecond(true);
   assertTrue(saved());assertTrue("return must display true grant",sw(h.a).isChecked());
   h.tap(sw(h.a));h.idle();assertFalse("single tap really revokes",saved());h.none();assertEquals(0,h.wire.opens);
 }
 @Test public void revokedElsewhereReturnsOffAndNeedsFreshConfirmation(){
   seedRecentCheck();grant(h.a);enterSecond(true);assertTrue(sw(second.get()).isChecked());
   h.tap(sw(second.get()));h.idle();assertFalse(saved());leaveSecond(true);
   assertFalse("return must display revoked state",sw(h.a).isChecked());
   prompt(h.a);prompt();assertFalse(saved());assertEquals(0,h.wire.opens);
 }
 @Test public void foregroundWindowsObserveEachOthersConsentWithoutNewCheck(){
   seedRecentCheck();enterSecond(false);grant(second.get());assertTrue("also visible first settings",sw(h.a).isChecked());
   h.tap(sw(h.a));h.idle();assertFalse(saved());assertFalse(sw(second.get()).isChecked());assertEquals(0,h.wire.opens);
 }
 @Test public void keepThenQueuedEnableCannotGrantOnlineChecks(){
   prompt(h.a);AlertDialog d=prompt();h.tap(d.getButton(-2));h.tap(d.getButton(-1));h.idle();
   assertFalse("queued old enable is not consent",saved());assertFalse(sw(h.a).isChecked());h.none();
 }
 @Test public void discardedPromptDoesNotOverwriteNewerConsent(){
   seedRecentCheck();prompt(h.a);AlertDialog old=prompt();enterSecond(true);grant(second.get());leaveSecond(true);
   // A saved reference to the withdrawn control models an already-dispatched input callback.
   h.tap(old.getButton(-2));h.idle();assertTrue("cancel cannot revoke grant from second activity",saved());assertTrue(sw(h.a).isChecked());
 }
 @Test public void anotherVisibleWindowGrantAndRevokeInvalidatesOldApproval(){
   seedRecentCheck();enterSecond(false);prompt(h.a);AlertDialog old=prompt();
   grant(second.get());h.tap(sw(second.get()));h.idle();assertFalse(saved());
   h.tap(old.getButton(-1));h.idle();assertFalse("superseded consent cannot outlive a newer grant and revocation",saved());assertFalse(sw(h.a).isChecked());
 }
 @Test public void discardedEnableDoesNotSilentlyRestartAutomaticChecks(){
   seedRecentCheck();prompt(h.a);AlertDialog old=prompt();enterSecond(true);grant(second.get());h.tap(sw(second.get()));h.idle();leaveSecond(true);
   h.tap(old.getButton(-1));h.idle();assertFalse("old prompt cannot revive revoked choice",saved());assertFalse(sw(h.a).isChecked());h.none();
 }
}
