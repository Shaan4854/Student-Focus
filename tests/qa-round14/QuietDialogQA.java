import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class QuietDialogQA {
 final String A="10000000-0000-4000-8000-000000000001", B="10000000-0000-4000-8000-000000000002";
 Context app;MainActivity a; NotificationManager nm; AndroidQuietPort p; ActivityController<MainActivity> ctl;
 @Before public void setup(){app=RuntimeEnvironment.getApplication();nm=app.getSystemService(NotificationManager.class);
  if(Build.VERSION.SDK_INT>=35)assertEquals(System.getProperty("quiet.qa.locale","en-rUS").substring(0,2),app.getResources().getConfiguration().getLocales().get(0).getLanguage());
  p=new AndroidQuietPort(app);p.save(null);Settings.Global.putInt(app.getContentResolver(),"boot_count",5); grant(true);
  ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();a.navigate("settings");idle();}
 @After public void done(){ctl.pause().stop().destroy();}
 void grant(boolean yes){Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(yes);}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 View find(View v,String text){if(v instanceof TextView && text.contentEquals(((TextView)v).getText()))return v;
 if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=find(g.getChildAt(i),text);if(x!=null)return x;}}return null;}
 String add(String token,boolean record){String id=p.create(token);assertNotNull("shadow-created owned rule",id);
 if(record){long up=SystemClock.elapsedRealtime();assertTrue(p.save(new QuietRecord(token,id,5,up,up+1500000,System.currentTimeMillis()+1500000)));}return id;}
 AlertDialog open(){View v=find(a.getWindow().getDecorView(),"Quiet notifications");assertNotNull(v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.performClick());idle();return ShadowAlertDialog.getLatestAlertDialog();}
 void stop(AlertDialog d){assertEquals("Stop quiet time",d.getButton(-1).getText());assertTrue(d.getButton(-1).performClick());idle();}
 void changed(){String m=Shadows.shadowOf(ShadowAlertDialog.getLatestAlertDialog()).getMessage().toString();assertTrue("No false success: "+m,!m.contains("quiet rule removed.") && !m.contains("quiet time stopped."));}
 @Test public void currentStopWorks(){String id=add(A,true);stop(open());assertNull(nm.getAutomaticZenRule(id));assertNull(p.record());}
 @Test public void previousSheetCannotRemoveNewQuiet(){String id=add(A,true);AlertDialog old=open();assertTrue(p.remove(id,A));String replacement=add(B,true);stop(old);assertNotNull("Later rule retained",nm.getAutomaticZenRule(replacement));assertEquals(B,p.record().getToken());changed();stop(open());assertNull(nm.getAutomaticZenRule(replacement));}
 @Test public void noFalseReceiptForAlreadyStopped(){String id=add(A,true);AlertDialog old=open();assertTrue(p.remove(id,A));p.save(null);stop(old);changed();}
 @Test public void addedOrphanNotInStopScope(){String id=add(A,true);AlertDialog old=open();String extra=add(B,false);stop(old);assertNotNull(nm.getAutomaticZenRule(extra));assertNotNull(nm.getAutomaticZenRule(id));changed();AlertDialog fresh=open();assertTrue("Multiple rule cleanup is explicit",Shadows.shadowOf(fresh).getMessage().toString().contains("2 Student Focus temporary quiet rules"));stop(fresh);assertNull(nm.getAutomaticZenRule(id));assertNull(nm.getAutomaticZenRule(extra));}
 @Test public void committedStopWithAccessRevoked(){add(A,true);AlertDialog old=open();grant(false);stop(old);assertNotNull(p.record());changed();}
 @Test public void unmarkedRuleNotInScope(){String id=add(A,true);AlertDialog old=open();
  AutomaticZenRule r=new AutomaticZenRule.Builder("Another mode",android.net.Uri.parse("condition://other/abc")).setConfigurationActivity(new ComponentName(app,MainActivity.class)).build();
  String other=nm.addAutomaticZenRule(r);assertNotNull(other);stop(old);assertNull(nm.getAutomaticZenRule(id));assertNotNull(nm.getAutomaticZenRule(other));}

 @Implements(NotificationManager.class)
 public static class UnreadableModes extends org.robolectric.shadows.ShadowNotificationManager{
  @Implementation protected java.util.Map<String,AutomaticZenRule> getAutomaticZenRules(){throw new IllegalStateException("simulated unavailable modes");}
 }
 @Test @Config(sdk=35,shadows={UnreadableModes.class}) public void unreadableStatusOffersSystemControlsNotUnverifiedStop(){
  AlertDialog d=open();assertEquals("Android settings",d.getButton(-1).getText());assertTrue(Shadows.shadowOf(d).getMessage().toString().contains("unverified"));
 }
 @Test @Config(sdk=30) public void legacyAndroidUsesOnlyVoluntaryNativeControls(){
  AlertDialog d=open();assertEquals("Android settings",d.getButton(-1).getText());assertTrue(Shadows.shadowOf(d).getMessage().toString().contains("does not change global DND"));assertNull(p.record());}
 @Test public void changedEnabledStateDoesNotBlockExplicitStop(){
  String id=add(A,true);AlertDialog old=open();AutomaticZenRule r=nm.getAutomaticZenRule(id);r.setEnabled(false);assertTrue(nm.updateAutomaticZenRule(id,r));stop(old);assertNull(nm.getAutomaticZenRule(id));}
 @Test public void oldSheetCannotRemoveWhenLocalRecoveryRecordReplaced(){
  String id=add(A,true);AlertDialog old=open();p.save(null);stop(old);assertNotNull(nm.getAutomaticZenRule(id));changed();stop(open());assertNull(nm.getAutomaticZenRule(id));}
}
