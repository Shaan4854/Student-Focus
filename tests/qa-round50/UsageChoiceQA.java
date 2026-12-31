import android.app.*;import android.content.*;import android.os.*;import android.provider.Settings;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.*;import org.robolectric.shadows.*;import static org.junit.Assert.*;import static org.robolectric.Shadows.shadowOf;
/** Real production native Settings/Insights UI, SQLite rule, usage reader and Guard decision.
 * AppOps, OS launches, foreground windows and Android service connection are framework fixtures.
 * No Accessibility or AppOps grant is changed by the application; no retail applications used. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={SelectiveJourneyQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class UsageChoiceQA {
 final SelectiveJourneyQA f=new SelectiveJourneyQA(); ActivityController<MainActivity> c; long rule;
 @Before public void init()throws Exception{f.setup();f.store.clearRules();rule=f.add("LIMIT","Reader");f.flush();shadowOf(f.g.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),f.g.getPackageName(),AppOpsManager.MODE_IGNORED);assertEquals(Integer.parseInt(System.getProperty("access.qa.sdk")),Build.VERSION.SDK_INT);
 c=Robolectric.buildActivity(MainActivity.class).setup().visible().windowFocusChanged(true);f.idle();}
 @After public void cleanup(){if(c!=null)c.pause().stop().destroy();f.end();}
 View root(){return c.get().getWindow().getDecorView();}
 void click(View v){assertNotNull("expected attached native button",v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.isAttachedToWindow());assertTrue(v.performClick());f.idle();}
 Intent next(){return shadowOf(c.get()).getNextStartedActivity();}
 void protectedBudget()throws Exception{assertEquals(1,f.store.rules().size());com.shaanguard.studyfocus.Rule r=f.store.rules().get(0);assertEquals(rule,r.getId());assertEquals("LIMIT",r.getMode());assertTrue(r.getEnabled());assertFalse(UsageReader.INSTANCE.hasAccess(f.g));f.flush();f.entry(SelectiveJourneyQA.Surface.WATCH);f.flush();f.absent();f.checkCount(0);}
 AlertDialog ask(String location)throws Exception{c.get().navigate(location);f.idle();
 if(location.equals("insights")){View button=null;for(int i=0;i<300&&button==null;i++){f.idle();button=f.text(root(),"About optional Usage Access");if(button==null)button=f.text(root(),"Open Usage Access settings");if(button==null)Thread.sleep(10);}click(button);}
 else click(f.text(root(),"Optional for daily budgets and usage totals."));
 assertNull("No external settings before local review",next());AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);assertTrue(d.isShowing());assertEquals("Not now",d.getButton(-2).getText().toString());assertEquals("Open Android settings",d.getButton(-1).getText().toString());return d;}
 void singleLaunch(){Intent i=next();assertNotNull(i);assertEquals(Settings.ACTION_USAGE_ACCESS_SETTINGS,i.getAction());assertNull("only one OS launch",next());}
 @Test public void settingsDeclinePreservesNonEnforcingBudget()throws Exception{click(ask("settings").getButton(-2));assertNull(next());protectedBudget();}
 @Test public void settingsAcceptLaunchesWithoutGrantingAccess()throws Exception{click(ask("settings").getButton(-1));singleLaunch();protectedBudget();}
 @Test public void insightsExplainsBeforeLeavingAndSupportsDecline()throws Exception{click(ask("insights").getButton(-2));assertNull(next());protectedBudget();}
 @Test public void insightsAcceptOnlyOpensStockUsagePanel()throws Exception{click(ask("insights").getButton(-1));singleLaunch();protectedBudget();}
 @Test public void oldButtonAfterBackCannotLaunch()throws Exception{AlertDialog d=ask("settings");View old=d.getButton(-1);d.cancel();f.idle();old.performClick();f.idle();assertNull("withdrawn request",next());protectedBudget();}
 @Test public void oldButtonAfterStoppingHostCannotLaunch()throws Exception{AlertDialog d=ask("settings");View old=d.getButton(-1);c.windowFocusChanged(false).pause().stop();old.performClick();f.idle();c.restart().start().resume().visible().windowFocusChanged(true);f.idle();assertNull("background request",next());protectedBudget();}
 @Test public void repeatedPositiveCannotOpenTwoPanels()throws Exception{View button=ask("settings").getButton(-1);button.performClick();button.performClick();f.idle();singleLaunch();protectedBudget();}
 @Test public void routeChangeInvalidatesOldSettingsAction()throws Exception{View button=ask("settings").getButton(-1);c.get().navigate("focus");f.idle();button.performClick();f.idle();assertNull("old page request",next());protectedBudget();}
}
