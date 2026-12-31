import android.accessibilityservice.*;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import java.util.*;
import java.lang.reflect.Field;

/** Public framework state is modeled; production MainActivity, GuardService, saved rules, and attached
 * Views are real host-compiled code. This is not an on-device system grant or retail-app test. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={SelectiveJourneyQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class AccessReturnQA {
 final SelectiveJourneyQA f=new SelectiveJourneyQA();
 ActivityController<MainActivity> ctl; AlertDialog dialog;
 @Before public void setup() throws Exception {f.setup();select(own(),true);assertEquals(Integer.parseInt(System.getProperty("access.qa.sdk")),Build.VERSION.SDK_INT);}
 @After public void close(){if(dialog!=null)dialog.dismiss();if(ctl!=null)ctl.pause().stop().destroy();f.end();}
 String own(){return new ComponentName(f.g,GuardService.class).flattenToString();}
 void select(String raw,boolean bound)throws Exception{
   Settings.Secure.putString(f.g.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,raw);
   AccessibilityServiceInfo desc=new AccessibilityServiceInfo();
   ResolveInfo ri=new ResolveInfo();ri.serviceInfo=new ServiceInfo();ri.serviceInfo.name=GuardService.class.getName();ri.serviceInfo.packageName=f.g.getPackageName();
   Field fk=AccessibilityServiceInfo.class.getDeclaredField("mResolveInfo");fk.setAccessible(true);fk.set(desc,ri);
   shadowOf(f.g.getSystemService(AccessibilityManager.class)).setEnabledAccessibilityServiceList(bound?Collections.singletonList(desc):Collections.emptyList());
 }
 TextView find(View v,String prefix){
   if(v instanceof TextView&&((TextView)v).getText().toString().startsWith(prefix))return (TextView)v;
   if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){TextView found=find(group.getChildAt(i),prefix);if(found!=null)return found;}}
   return null;
 }
 TextView get(String prefix){TextView v=find(dialog.getWindow().getDecorView(),prefix);assertNotNull("missing "+prefix,v);return v;}
 void click(View v){assertNotNull(v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.isAttachedToWindow());assertTrue(v.performClick());f.idle();}
 void open(){
   ctl=Robolectric.buildActivity(MainActivity.class).setup().visible().windowFocusChanged(true);
   click(find(ctl.get().getWindow().getDecorView(),"Protection · "));dialog=ShadowAlertDialog.getLatestAlertDialog();assertTrue(dialog.isShowing());
 }
 void away(){ctl.windowFocusChanged(false).pause().stop();}
 void back(){ctl.restart().start().resume().visible().windowFocusChanged(true);f.idle();assertTrue("must be same open dialog",dialog.isShowing());}
 void intact()throws Exception{
   assertTrue(f.store.getPrefs().getBoolean("consented",false));assertTrue(f.store.getPrefs().getBoolean("protection_enabled",false));
   assertEquals(3,f.store.rules().size());assertTrue(f.store.rules().stream().anyMatch(r->r.getId()==f.shorts&&r.getEnabled()));
   assertNull("no unsolicited Android settings",shadowOf(ctl.get()).getNextStartedActivity());
 }
 @Test public void revokedSwitchCannotKeepPermissionOrOldRuleReadiness()throws Exception{
   open();TextView a=get("Accessibility · On in Android");TextView h=get("Protection · Experimental");get("Service · Connected");
   away();select("",false);back();assertSame(a,get("Accessibility · Off in Android"));assertSame(h,get("Protection · Permission off"));
   get("Service · Disconnected");get("YouTube Shorts · Saved · Permission off");get("No current interruption is verified.");intact();
 }
 @Test public void restoredSwitchWithoutBindingCannotClaimConnected()throws Exception{
   select("",false);open();get("Protection · Permission off");away();select(own(),false);back();
   get("Accessibility · On in Android");get("Service · Disconnected");get("Protection · Disconnected");get("YouTube Shorts · Saved · Disconnected");intact();
 }
 @Test public void selectedServiceReconnectsButRetailFeatureRemainsUnverified()throws Exception{
   select(own(),false);open();get("Protection · Disconnected");away();select(own(),true);back();
   get("Service · Connected");get("Protection · Experimental · unverified");get("No current interruption is verified.");intact();
 }
 @Test public void conflictingEvidenceThenRecoveryNeverTreatedAsGrant()throws Exception{
   open();away();select("",true);back();get("Accessibility · Unverified");get("Protection · Permission unverified");get("YouTube Shorts · Saved · Permission unverified");
   away();select(own(),true);back();get("Accessibility · On in Android");get("Protection · Experimental · unverified");intact();
 }
 @Test public void revokedGrantKeepsRecoveryVoluntary()throws Exception{
   open();away();select("",false);back();click(get("Accessibility · Off in Android"));assertFalse(dialog.isShowing());
   Intent intent=shadowOf(ctl.get()).getNextStartedActivity();assertNotNull(intent);assertEquals(Settings.ACTION_ACCESSIBILITY_SETTINGS,intent.getAction());
   assertEquals("",Settings.Secure.getString(f.g.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES));intact();
 }
 @Test public void unaffectedReturnPreservesOptionalTestAndRowIdentity()throws Exception{
   open();TextView h=get("Protection · Experimental"),btn=get("Start local test");click(btn);away();back();
   assertSame(h,get("Protection · Experimental"));assertSame(btn,get("Stop and clear test"));click(btn);get("Entry test off");intact();
 }
 @Test public void otherComponentIsNotOurGrantAndManualRefreshStillWorks()throws Exception{
   select("org.example.fixture/.OtherService",false);open();get("Accessibility · Off in Android");get("Protection · Permission off");
   select(own(),true);click(dialog.getButton(AlertDialog.BUTTON_POSITIVE));get("Accessibility · On in Android");get("Protection · Experimental");intact();
 }
}
