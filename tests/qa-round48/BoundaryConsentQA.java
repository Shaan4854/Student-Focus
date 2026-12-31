import android.app.*;import android.content.*;import android.os.*;import android.provider.Settings;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;
import org.robolectric.android.controller.*;import org.robolectric.shadows.*;import static org.junit.Assert.*;import static org.robolectric.Shadows.shadowOf;
import java.util.*;
/** Actual Settings/Rules disclosure, native SQLite and service callbacks; Android binding, target
 * windows, OS Activity launch and lifecycle are modeled. A started settings Intent is NOT a grant. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={SelectiveJourneyQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class BoundaryConsentQA {
 final SelectiveJourneyQA f=new SelectiveJourneyQA(); List<ActivityController<MainActivity>> activities=new ArrayList<>();List<AlertDialog> dialogs=new ArrayList<>();
 long block;String originalGrant;
 @Before public void init()throws Exception{f.setup();f.store.clearRules();block=f.add("BLOCK","Reader");f.store.getPrefs().edit().putBoolean("consented",false).putBoolean("protection_enabled",false).commit();f.flush();
 originalGrant=Settings.Secure.getString(f.g.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);assertEquals(Integer.parseInt(System.getProperty("access.qa.sdk")),Build.VERSION.SDK_INT);}
 @After public void end(){for(AlertDialog d:dialogs)if(d.isShowing())d.dismiss();Collections.reverse(activities);for(ActivityController<MainActivity> c:activities)c.pause().stop().destroy();f.end();}
 ActivityController<MainActivity> screen(String tab){ActivityController<MainActivity> a=Robolectric.buildActivity(MainActivity.class).setup().visible().windowFocusChanged(true);a.get().navigate(tab);f.idle();activities.add(a);return a;}
 void click(View v){assertNotNull("missing control",v);while(!v.isClickable())v=(View)v.getParent();assertTrue("attached user control",v.isAttachedToWindow());assertTrue(v.performClick());f.idle();}
 void label(ActivityController<MainActivity> a,String text){click(f.text(a.get().getWindow().getDecorView(),text));}
 AlertDialog open(ActivityController<MainActivity> a,String tab){label(a,tab.equals("rules")?"Set up protection (optional)":"Set up app protection (optional)");AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d.isShowing());dialogs.add(d);return d;}
 void prefs(boolean consent,boolean enabled){assertEquals("local consent",consent,f.store.getPrefs().getBoolean("consented",false));assertEquals("master",enabled,f.store.getPrefs().getBoolean("protection_enabled",false));
 assertEquals("Android selection not mutated",originalGrant,Settings.Secure.getString(f.g.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES));assertEquals(1,f.store.rules().size());assertEquals(block,f.store.rules().get(0).getId());}
 Intent next(ActivityController<MainActivity> a){return shadowOf(a.get()).getNextStartedActivity();}
 void launchedOnce(ActivityController<MainActivity>a){Intent i=next(a);assertNotNull("expected Android settings",i);assertEquals(Settings.ACTION_ACCESSIBILITY_SETTINGS,i.getAction());assertNull("single launch only",next(a));}
 void target(boolean blocked)throws Exception{f.flush();f.entry(SelectiveJourneyQA.Surface.WATCH);if(blocked){f.shown("Reader is on your focus list. You are always in control.");f.checkCount(1);}else{f.absent();f.checkCount(0);}}
 @Test public void freshAcceptStartsSettingsButCannotGrantSystemPermission()throws Exception{ActivityController<MainActivity>a=screen("rules");click(open(a,"rules").getButton(-1));prefs(true,true);launchedOnce(a);target(true);}
 @Test public void notNowLeavesRuleSavedButInactive()throws Exception{ActivityController<MainActivity>a=screen("settings");click(open(a,"settings").getButton(-2));prefs(false,false);assertNull(next(a));target(false);}
 @Test public void settingsOnlyAllowsReviewWithoutLocalConsent()throws Exception{ActivityController<MainActivity>a=screen("settings");click(open(a,"settings").getButton(-3));prefs(false,false);launchedOnce(a);target(false);}
 @Test public void backWithdrawsQueuedAcceptance()throws Exception{ActivityController<MainActivity>a=screen("settings");AlertDialog d=open(a,"settings");assertTrue(d.getButton(-1).performClick());d.cancel();f.idle();prefs(false,false);assertNull(next(a));target(false);}
 @Test public void backWithdrawsQueuedSettingsReview()throws Exception{ActivityController<MainActivity>a=screen("settings");AlertDialog d=open(a,"settings");assertTrue(d.getButton(-3).performClick());d.cancel();f.idle();prefs(false,false);assertNull("dismissed review must not send user away",next(a));target(false);}
 @Test public void duplicatedAcceptStartsSettingsOnce()throws Exception{ActivityController<MainActivity>a=screen("rules");View v=open(a,"rules").getButton(-1);assertTrue(v.performClick());assertTrue(v.performClick());f.idle();prefs(true,true);launchedOnce(a);target(true);}
 @Test public void stoppedHostDoesNotEnableOrLaunch()throws Exception{ActivityController<MainActivity>a=screen("rules");AlertDialog d=open(a,"rules");a.windowFocusChanged(false).pause().stop();assertTrue(d.getButton(-1).performClick());f.idle();a.restart().start().resume().visible().windowFocusChanged(true);f.idle();prefs(false,false);assertNull(next(a));target(false);}
 void staleAcrossSecondActivity(boolean pause)throws Exception{ActivityController<MainActivity>a=screen("rules");AlertDialog old=open(a,"rules");a.windowFocusChanged(false).pause().stop();
 ActivityController<MainActivity>b=screen("settings");click(open(b,"settings").getButton(-1));launchedOnce(b);label(b,pause?"Pause for 15 minutes":"Turn protection off");
 long deadline=f.store.getPrefs().getLong("pause_until_wall",0L);if(pause)assertTrue("newer temporary pause",deadline>System.currentTimeMillis());else prefs(true,false);
 b.windowFocusChanged(false).pause().stop().destroy();activities.remove(b);a.restart().start().resume().visible().windowFocusChanged(true);f.idle();assertTrue("original disclosure still open",old.isShowing());click(old.getButton(-1));
 prefs(true,pause);assertEquals("do not clear a newer pause",deadline,f.store.getPrefs().getLong("pause_until_wall",0L));assertNull("obsolete opt-in must not launch OS settings",next(a));target(false);}
 @Test public void staleOfferCannotUndoExplicitOff()throws Exception{staleAcrossSecondActivity(false);}
 @Test public void staleOfferCannotCancelNewerFifteenMinutePause()throws Exception{staleAcrossSecondActivity(true);}
}
