import android.app.*;
import android.app.admin.DevicePolicyManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Real MainActivity controls, lifecycle and SQLite. Only the platform policy and feature
 * availability are controlled: Android owns the permission and this fixture cannot grant one. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={AdminConsentJourneyQA.Policy.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class AdminConsentJourneyQA {
 @Implements(DevicePolicyManager.class) public static class Policy extends ShadowDevicePolicyManager {
  static final Set<ComponentName> active=new HashSet<>();static final List<ComponentName> removals=new ArrayList<>();static boolean unknown;
  @Override @Implementation protected boolean isAdminActive(ComponentName who){if(unknown)throw new SecurityException("fixture unavailable");return active.contains(who);}
  @Override @Implementation protected void removeActiveAdmin(ComponentName who){removals.add(who);/* no immediate platform completion */}
 }
 ActivityController<MainActivity> ctl; MainActivity a; FocusStore store; ComponentName own;long rule;
 void idle(){shadowOf(Looper.getMainLooper()).idle();}
 @Before public void open(){
  Policy.active.clear();Policy.removals.clear();Policy.unknown=false;
  Context app=RuntimeEnvironment.getApplication();shadowOf(app.getPackageManager()).setSystemFeature(PackageManager.FEATURE_DEVICE_ADMIN,true);
  store=FocusStore.Companion.get(app);store.clearRules();
  store.getPrefs().edit().putBoolean("consented",false).putBoolean("protection_enabled",false).commit();
  rule=store.saveRule(new com.shaanguard.studyfocus.Rule(0,"qa.fixture.lamp","A fixture lamp","BLOCK",10,10,0,0,127,true,false,""));
  ctl=Robolectric.buildActivity(MainActivity.class).setup().visible().windowFocusChanged(true);a=ctl.get();own=new ComponentName(a,FocusAdminReceiver.class);idle();
  assertEquals(Integer.parseInt(System.getProperty("admin.qa.sdk")),Build.VERSION.SDK_INT);
  assertEquals(System.getProperty("timer.qa.locale").substring(0,2),a.getResources().getConfiguration().getLocales().get(0).getLanguage());
 }
 @After public void close(){if(ctl!=null)ctl.pause().stop().destroy();Policy.unknown=false;Policy.active.clear();Policy.removals.clear();}
 View screen(){return a.getWindow().getDecorView();}
 TextView seek(View v,String prefix){if(v instanceof TextView&&((TextView)v).getText().toString().startsWith(prefix))return (TextView)v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){TextView t=seek(g.getChildAt(i),prefix);if(t!=null)return t;}}return null;}
 TextView get(View v,String prefix){TextView t=seek(v,prefix);assertNotNull("missing "+prefix,t);return t;}
 void click(View t){assertNotNull(t);while(!t.isClickable())t=(View)t.getParent();assertTrue(t.isAttachedToWindow());assertTrue(t.performClick());idle();}
 void click(View v,String text){click(get(v,text));}
 AlertDialog dialog(){AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);assertTrue(d.isShowing());return d;}
 void button(AlertDialog d,int which){click(d.getButton(which));}
 void leave(){ctl.windowFocusChanged(false).pause().stop();}
 void back(){ctl.restart().start().resume().visible().windowFocusChanged(true);idle();}
 void settings(){a.navigate("settings");idle();}
 View inside(AlertDialog d){return d.getWindow().getDecorView();}
 void unchanged(){assertEquals(1,store.rules().size());assertEquals(rule,store.rules().get(0).getId());assertTrue(store.rules().get(0).getEnabled());assertEquals(0,store.interventionCountToday());
  assertFalse(store.getPrefs().getBoolean("consented",false));assertFalse(store.getPrefs().getBoolean("protection_enabled",false));}
 Intent pop(){return shadowOf(a).getNextStartedActivity();}
 void grantPrompt(){
  click(screen(),"Device Admin · Off");button(dialog(),AlertDialog.BUTTON_POSITIVE);
  Intent i=pop();assertNotNull("stock request missing",i);assertEquals(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN,i.getAction());assertEquals(own,i.getParcelableExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN));assertNotNull(i.getStringExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION));
  assertNull(pop());assertTrue(Policy.removals.isEmpty());
 }
 @Test public void cancelAndDeclineDoNotGrantOrActivateRules(){
  click(screen(),"Protection · ");AlertDialog d=dialog();click(inside(d),"Uninstall reminder · Off");
  click(screen(),"Device Admin · Off");button(dialog(),AlertDialog.BUTTON_NEGATIVE);assertNull(pop());unchanged();
  grantPrompt();leave();back();get(screen(),"Device Admin · Off");unchanged();assertNull(pop());
 }
 @Test public void promptReturnChecksExactCurrentComponentAndRecoveryRoute(){
  settings();grantPrompt();leave();Policy.active.add(new ComponentName("qa.other.preview",own.getClassName()));back();get(screen(),"Device Admin · Off");
  grantPrompt();leave();Policy.active.add(own);back();get(screen(),"Device Admin · On");unchanged();
  click(screen(),"Device Admin · On");button(dialog(),AlertDialog.BUTTON_NEUTRAL);
  assertEquals(Settings.ACTION_SECURITY_SETTINGS,pop().getAction());assertNull(pop());assertTrue(Policy.removals.isEmpty());
  leave();Policy.active.remove(own);back();get(screen(),"Device Admin · Off");unchanged();
 }
 @Test public void delayedRemovalRemainsOnUntilAndroidConfirms(){
  Policy.active.add(own);settings();click(screen(),"Device Admin · On");button(dialog(),AlertDialog.BUTTON_POSITIVE);
  assertEquals(Collections.singletonList(own),Policy.removals);get(screen(),"Device Admin · On");
  shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700));get(screen(),"Device Admin · On");
  leave();Policy.active.remove(own);back();get(screen(),"Device Admin · Off");unchanged();
 }
 @Test public void stalePositiveIntentCannotReverseAChangeInAndroid(){
  settings();click(screen(),"Device Admin · Off");AlertDialog old=dialog();leave();Policy.active.add(own);back();button(old,AlertDialog.BUTTON_POSITIVE);
  assertNull(pop());assertTrue(Policy.removals.isEmpty());get(screen(),"Device Admin · On");
  click(screen(),"Device Admin · On");old=dialog();leave();Policy.active.remove(own);back();button(old,AlertDialog.BUTTON_POSITIVE);
  assertNull(pop());assertTrue(Policy.removals.isEmpty());get(screen(),"Device Admin · Off");unchanged();
 }
 @Test public void openDiagnosticReflectsExternalRevocationOnReturn(){
  Policy.active.add(own);click(screen(),"Protection · ");AlertDialog d=dialog();TextView row=get(inside(d),"Uninstall reminder · On");
  leave();Policy.active.remove(own);back();assertTrue(d.isShowing());assertSame("preserve accessible row",row,get(inside(d),"Uninstall reminder · Off"));
  assertNull(pop());unchanged();
 }
 @Test public void openDiagnosticReflectsUnavailableAndRecoveryWithoutConsent(){
  click(screen(),"Protection · ");AlertDialog d=dialog();TextView row=get(inside(d),"Uninstall reminder · Off");
  leave();Policy.unknown=true;back();assertSame(row,get(inside(d),"Uninstall reminder · Unverified"));
  click(inside(d),"Uninstall reminder · Unverified");click(screen(),"Device Admin · Unverified");AlertDialog help=dialog();
  get(inside(help),"Device Admin status unverified");button(help,AlertDialog.BUTTON_POSITIVE);assertEquals(Settings.ACTION_SECURITY_SETTINGS,pop().getAction());
  leave();Policy.unknown=false;Policy.active.add(own);back();get(screen(),"Device Admin · On");unchanged();assertTrue(Policy.removals.isEmpty());
 }
 @Test public void localPauseWhenAdminIsRevokedDoesNotReopenConsent(){
  store.getPrefs().edit().putBoolean("consented",true).putBoolean("protection_enabled",true).commit();Policy.active.add(own);settings();
  leave();Policy.active.remove(own);Policy.unknown=true;back();get(screen(),"Device Admin · Unverified");
  click(screen(),"Pause for 15 minutes");get(screen(),"Resume now");assertTrue(store.getPrefs().getLong("pause_until_wall",0)>System.currentTimeMillis());
  assertTrue(store.rules().get(0).getEnabled());assertNull(pop());assertTrue(Policy.removals.isEmpty());
 }
}
