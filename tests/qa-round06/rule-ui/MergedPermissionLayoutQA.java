import android.app.*;import android.app.admin.DevicePolicyManager;
import android.content.*;import android.os.*;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.junit.Test;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;import static org.robolectric.Shadows.shadowOf;
import java.time.*;import static org.junit.Assert.*;
/** Actual integrated MainActivity permission/recovery navigation in disposable JVM. No Android grants. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="w320dp-h533dp-port-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MergedPermissionLayoutQA extends CalmQA {
 @Override public void matrix(){}
 void ok(boolean b,String text){assertTrue(text,b);System.out.println("MERGED-R5 API"+Build.VERSION.SDK_INT+" PASS "+text);}
 void relayout(MainActivity a){layout(a,320,533);layout(a,320,533);}
 void tap(MainActivity a,View label){
   View v=need(label,"control");
   while(v!=null&&(!v.isClickable()||!v.isEnabled()))v=v.getParent() instanceof View?(View)v.getParent():null;
   assertNotNull(v);v.requestRectangleOnScreen(new android.graphics.Rect(0,0,v.getWidth(),Math.min(v.getHeight(),80)),true);
   shadowOf(Looper.getMainLooper()).idle();assertTrue(v.performClick());relayout(a);
 }
 @Test public void voluntaryRecovery() throws Exception{
   RuntimeEnvironment.setFontScale(2f);prefs().edit().putString("theme_style","after").putBoolean("dark",true).putBoolean("consented",false).putBoolean("protection_enabled",false).putLong("pause_until_wall",0).commit();
   FocusStore fs=FocusStore.Companion.get(app());long id=fs.saveRule(new Rule(0,"fixture.example.selected","Synthetic selected","BLOCK",30,10,0,0,127,true,false,""));
   ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();relayout(a);
   tap(a,desc(a,"Open settings"));ok(text(a,"Settings.")!=null,"actual merged Settings heading reachable at 200%");
   View admin=need(prefix(a,"Device Admin · "),"Device Admin truthful row");String status=visibleText(admin);
   ok(status.endsWith("Off")||status.endsWith("Unverified"),"no unearned admin-active status");
   tap(a,admin);AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);
   Button review=status.endsWith("Unverified")?d.getButton(AlertDialog.BUTTON_POSITIVE):d.getButton(AlertDialog.BUTTON_NEUTRAL);
   ok(review!=null&&review.getText().toString().contains("Android settings"),"optional admin stock recovery reachable without activation");
   review.performClick();shadowOf(Looper.getMainLooper()).idle();Intent adminIntent=shadowOf(a).getNextStartedActivity();
   ok(adminIntent!=null&&adminIntent.getAction()!=null&&adminIntent.getAction().contains("android.settings"),"admin review launches stock settings intent in JVM only");
   ok(!prefs().getBoolean("consented",false)&&!prefs().getBoolean("protection_enabled",false)&&prefs().getLong("pause_until_wall",-1)==0,"admin review does not opt in or change pause");
   relayout(a);View protection=need(text(a,"Set up app protection (optional)"),"setup protection");
   tap(a,protection);d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);
   Button android=d.getButton(AlertDialog.BUTTON_NEUTRAL);
   ok(android!=null&&android.getText().toString().equals("Android settings"),"neutral Android Accessibility review exists");
   android.performClick();shadowOf(Looper.getMainLooper()).idle();Intent accessIntent=shadowOf(a).getNextStartedActivity();
   ok(accessIntent!=null&&accessIntent.getAction()!=null&&accessIntent.getAction().contains("ACCESSIBILITY_SETTINGS"),"neutral review routes to stock accessibility settings");
   ok(!prefs().getBoolean("consented",false)&&!prefs().getBoolean("protection_enabled",false)&&prefs().getLong("pause_until_wall",-1)==0,"neutral accessibility review does not create local opt-in");
   // A synthetic saved opt-in is used solely to test local Pause availability
   // when no actual grant or connection exists.
   prefs().edit().putBoolean("consented",true).putBoolean("protection_enabled",true).commit();a.refresh();relayout(a);
   View pause=need(text(a,"Pause for 15 minutes"),"local pause available");
   tap(a,pause);
   ok(prefs().getLong("pause_until_wall",0)>System.currentTimeMillis(),"local pause remains available even without OS grant");
   View resume=need(text(a,"Resume now"),"local resume available");
   tap(a,resume);ok(prefs().getLong("pause_until_wall",-1)==0,"local resume clears only pause");
   ok(fs.rules().size()==1&&fs.rules().get(0).getId()==id&&fs.rules().get(0).getEnabled(),"all settings review and recovery preserves stored rule");
   View cur=need(prefix(a,"Protection · "),"current protection status");ok(!visibleText(cur).contains("Blocking now")&&!visibleText(cur).contains("Active enforcement"),"no live-protection claim without actual grant");
   stop(ctl);
 }
}
