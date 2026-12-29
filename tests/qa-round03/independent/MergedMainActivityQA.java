import android.app.*;import android.content.*;import android.view.*;import android.widget.*;import android.os.*;
import com.shaanguard.studyfocus.*;import org.junit.Test;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.shadows.ShadowAlertDialog;
import java.util.*;import static org.junit.Assert.*;
/** Independent integrated UI test; all data and Android services live in a JVM sandbox. No actual permission grant. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="w360dp-h640dp-port-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MergedMainActivityQA extends FlowQA {
 @Override public void flows(){}
 @Override public void matrix(){}
 void qc(boolean yes,String label){assertTrue(label,yes);System.out.println("MERGED-MAIN API"+Build.VERSION.SDK_INT+" PASS "+label);}
 @Test public void quietAndRulesRemainIndependentOfFocus(){
   prefs().edit().putString("theme_style","paper").putBoolean("dark",false).commit();
   FocusStore store=FocusStore.Companion.get(app());
   long ruleId=store.saveRule(new com.shaanguard.studyfocus.Rule(0,"fixture.example.selected","Selected study fixture","BLOCK",30,10,0,0,127,true,false,""));
   qc(ruleId>0,"synthetic ordinary rule saved");
   NotificationManager manager=app().getSystemService(NotificationManager.class);
   int initialFilter=manager.getCurrentInterruptionFilter();
   qc(!manager.isNotificationPolicyAccessGranted(),"optional Quiet permission off in fresh simulated environment");
   ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();layout(a,360,600);
   clickText(a,"Start session");
   FocusSnapshot live=snap(a);qc(live!=null,"starts timer without notification or Accessibility grants");
   need(desc(a,"Open settings"),"Settings").performClick();layout(a,360,600);
   clickText(a,"Quiet notifications");AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
   qc(d!=null&&d.isShowing(),"Quiet control dialog reachable during active timer");
   if(Build.VERSION.SDK_INT<35)
      qc(d.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString().equals("Android settings"),"legacy API only offers Android controls");
   else
      qc(d.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString().equals("Grant access"),"Android 15 voluntary grant offered, no false active rule or auto-start");
   d.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();layout(a,360,600);
   qc(snap(a)!=null&&snap(a).getId().equals(live.getId()),"closing Quiet does not end, reset or replace live timer");
   qc(manager.getCurrentInterruptionFilter()==initialFilter&&!manager.isNotificationPolicyAccessGranted(),"closing Quiet does not alter notification filter or permission");
   tab(a,"Rules");qc(text(a,"Selected study fixture")!=null,"merged Rules navigation retains existing ordinary rule");
   qc(store.rules().size()==1&&store.rules().get(0).getId()==ruleId&&store.rules().get(0).getEnabled(),"Quiet and timer do not mutate rules");
   tab(a,"Today");qc(text(a,"Open session")!=null,"Today shows existing live timer only");clickText(a,"Open session");qc(snap(a).getId().equals(live.getId()),"return to active Focus keeps original session");
   stop(ctl);
 }
}
