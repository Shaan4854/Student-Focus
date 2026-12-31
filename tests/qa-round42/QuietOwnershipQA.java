import android.app.*;
import android.content.*;
import android.net.Uri;
import android.database.sqlite.SQLiteOpenHelper;
import java.lang.reflect.Field;
import android.os.*;
import android.provider.Settings;
import android.service.notification.Condition;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** The Activity, dialogs, preference ledger and rule CRUD are real app code; access,
 * activation state, global filter and lifecycle delivery are controlled in-process. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={QuietOwnershipQA.Modes.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class QuietOwnershipQA{
 @Implements(NotificationManager.class) public static class Modes extends ShadowNotificationManager{
  static boolean unknown=false;static int globalWrites=0;
  @Implementation protected boolean isNotificationPolicyAccessGranted(){
   if(unknown)throw new IllegalStateException("unavailable from platform fixture");return super.isNotificationPolicyAccessGranted();}
  @Implementation protected boolean areAutomaticZenRulesUserManaged(){return true;}
  @Implementation protected int getAutomaticZenRuleState(String id){return Condition.STATE_TRUE;}
  @Implementation protected void setInterruptionFilter(int value){globalWrites++;super.setInterruptionFilter(value);}
 }
 Context app;MainActivity a;NotificationManager nm;AndroidQuietPort port;ActivityController<MainActivity> ctl;String session;
 void idle(){shadowOf(Looper.getMainLooper()).idle();}
 void grant(boolean value){shadowOf(nm).setNotificationPolicyAccessGranted(value);}
 void left(){ctl.windowFocusChanged(false).pause().stop();}
 void back(){ctl.restart().start().resume().visible().windowFocusChanged(true);idle();}
 TextView seek(View v,String prefix){if(v instanceof TextView&&((TextView)v).getText().toString().startsWith(prefix))return(TextView)v;
 if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){TextView t=seek(g.getChildAt(i),prefix);if(t!=null)return t;}}return null;}
 TextView get(View root,String prefix){TextView t=seek(root,prefix);assertNotNull("missing visible text: "+prefix,t);return t;}
 void click(View v){while(!v.isClickable())v=(View)v.getParent();assertTrue(v.isEnabled()&&v.isAttachedToWindow());assertTrue(v.performClick());idle();}
 View screen(){return a.getWindow().getDecorView();}
 AlertDialog last(){AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d!=null&&d.isShowing());return d;}
 View inside(AlertDialog d){return d.getWindow().getDecorView();}
 AlertDialog quiet(){click(get(screen(),"Quiet notifications"));return last();}
 AlertDialog diagnostics(){click(get(screen(),"View protection diagnostics"));return last();}
 String msg(AlertDialog d){return shadowOf(d).getMessage().toString();}
 void label(AlertDialog d,String text){assertEquals(text,d.getButton(-1).getText().toString());}
 void unchanged(){assertNotNull(SessionStore.INSTANCE.snapshot(a));assertEquals(session,SessionStore.INSTANCE.snapshot(a).getId());assertTrue(SessionStore.INSTANCE.entries(a,8,0).isEmpty());
  assertEquals("app must not change global filter",0,Modes.globalWrites);}
 String startQuiet(){AlertDialog d=quiet();label(d,"Quiet now");click(d.getButton(-1));d=last();assertTrue(msg(d),msg(d).contains("Quiet rule requested"));click(d.getButton(-1));QuietRecord r=port.record();assertNotNull(r);return r.getId();}
 String other(){return nm.addAutomaticZenRule(new AutomaticZenRule.Builder("Different mode",Uri.parse("condition://other/no-marker"))
  .setConfigurationActivity(new ComponentName(a,MainActivity.class)).setEnabled(true).build());}
 @Before public void setup()throws Exception{
 // Reset fixture singleton handles only as Robolectric changes the test directory.
 final SessionStore ledger=SessionStore.INSTANCE;
 for(String n:new String[]{"ledger","cached","loaded","lastPrune"}){
   Field f=SessionStore.class.getDeclaredField(n);f.setAccessible(true);
   if(n.equals("ledger")&&f.get(ledger)!=null)((SQLiteOpenHelper)f.get(ledger)).close();
   f.set(ledger,n.equals("loaded")?Boolean.FALSE:null);
  }
  Field store=FocusStore.class.getDeclaredField("INSTANCE");store.setAccessible(true);
  if(store.get(null)!=null){Field h=FocusStore.class.getDeclaredField("helper");h.setAccessible(true);((SQLiteOpenHelper)h.get(store.get(null))).close();}
  store.set(null,null);
 Modes.unknown=false;Modes.globalWrites=0;app=RuntimeEnvironment.getApplication();nm=app.getSystemService(NotificationManager.class);grant(true);
 Settings.Global.putInt(app.getContentResolver(),Settings.Global.BOOT_COUNT,9);port=new AndroidQuietPort(app);
 ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();idle();
 assertEquals(System.getProperty("quiet.qa.locale").substring(0,2),a.getResources().getConfiguration().getLocales().get(0).getLanguage());
 click(get(screen(),"Start session"));session=SessionStore.INSTANCE.snapshot(a).getId();a.navigate("settings");idle();}
 @After public void close(){Modes.unknown=false;ctl.pause().stop().destroy();}
 @Test public void liveDiagnosticTracksRevocationAndRegrantWithoutStartingAgain(){String id=startQuiet();AlertDialog d=diagnostics();TextView detail=get(inside(d),"Quiet rule active");
 left();grant(false);back();assertSame(detail,get(inside(d),"Access revoked"));assertEquals(id,port.record().getId());unchanged();
 // Robolectric removes system rules on revoke; regrant must not recreate one.
 left();grant(true);back();assertSame(detail,get(inside(d),"Quiet now"));assertNull(port.record());assertTrue(nm.getAutomaticZenRules().isEmpty());unchanged();}
 @Test public void platformDisablesOwnedRuleWhileDiagnosticIsBackgrounded(){String id=startQuiet(),other=other();AlertDialog d=diagnostics();TextView detail=get(inside(d),"Quiet rule active");
 left();AutomaticZenRule r=nm.getAutomaticZenRule(id);r.setEnabled(false);assertTrue(nm.updateAutomaticZenRule(id,r));back();
 assertSame(detail,get(inside(d),"Quiet rule inactive"));assertFalse(nm.getAutomaticZenRule(id).isEnabled());assertNotNull(nm.getAutomaticZenRule(other));unchanged();}
 @Test public void foregroundModesChangeIsVisibleWithoutReopeningDiagnostic(){String id=startQuiet();AlertDialog d=diagnostics();TextView detail=get(inside(d),"Quiet rule active");
 AutomaticZenRule rule=nm.getAutomaticZenRule(id);rule.setEnabled(false);assertTrue(nm.updateAutomaticZenRule(id,rule));
 a.sendBroadcast(new Intent(NotificationManager.ACTION_AUTOMATIC_ZEN_RULE_STATUS_CHANGED).setPackage(a.getPackageName()));idle();
 assertSame(detail,get(inside(d),"Quiet rule inactive"));unchanged();}
 @Test public void unknownAccessIsNotPresentedAsARevocationOrFreshConsent(){String id=startQuiet(),other=other();left();Modes.unknown=true;back();AlertDialog d=quiet();
 label(d,"Android settings");assertTrue(msg(d),msg(d).contains("access unverified"));assertFalse(msg(d),msg(d).contains("Access revoked"));assertEquals(id,port.record().getId());unchanged();
 click(d.getButton(-1));Intent route=shadowOf(a).getNextStartedActivity();assertNotNull(route);assertFalse(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS.equals(route.getAction()));
 left();Modes.unknown=false;back();assertNotNull(nm.getAutomaticZenRule(other));assertNotNull(nm.getAutomaticZenRule(id));d=quiet();label(d,"Stop quiet time");click(d.getButton(-1));
 assertNull(nm.getAutomaticZenRule(id));assertNotNull(nm.getAutomaticZenRule(other));assertNull(port.record());unchanged();}
 @Test public void unreadableAccessWithoutARecordIsNotAGrantRequest(){left();Modes.unknown=true;back();AlertDialog d=quiet();label(d,"Android settings");assertTrue(msg(d),msg(d).contains("access unverified"));assertNull(port.record());unchanged();}
 @Test public void voluntaryGrantOnlyDoesNotStartQuietOrChangeFocus(){grant(false);AlertDialog d=quiet();label(d,"Grant access");click(d.getButton(-1));assertEquals(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS,shadowOf(a).getNextStartedActivity().getAction());
 left();grant(true);back();assertNull(port.record());assertTrue(nm.getAutomaticZenRules().isEmpty());label(quiet(),"Quiet now");unchanged();}
 @Test @Config(sdk=30) public void legacySettingsPreservesIndependentSession(){AlertDialog d=quiet();label(d,"Android settings");click(d.getButton(-1));assertEquals("android.settings.ZEN_MODE_SETTINGS",shadowOf(a).getNextStartedActivity().getAction());
 left();grant(false);back();label(quiet(),"Android settings");assertNull(port.record());unchanged();}
 @Test @Config(sdk=30) public void legacyDiagnosticsDoesNotInferQuietFromPlatformOrTimer(){AlertDialog d=diagnostics();TextView detail=get(inside(d),"Open Android Do Not Disturb");left();Modes.unknown=true;back();assertSame(detail,get(inside(d),"Open Android Do Not Disturb"));assertNull(port.record());unchanged();}
}
