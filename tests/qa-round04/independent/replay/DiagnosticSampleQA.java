import android.app.*;import android.view.*;import android.widget.*;import android.os.Build;
import android.view.accessibility.AccessibilityWindowInfo;
import com.shaanguard.studyfocus.*;
import org.junit.Test;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.shadows.*;
import java.lang.reflect.Method;import java.util.*;
import static org.junit.Assert.*;import static org.robolectric.Shadows.shadowOf;
/** Synthetic UI and Android window framework fixture. A test-injected prior "attachment" is not a real overlay. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="w360dp-h640dp-port-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DiagnosticSampleQA extends CalmQA {
 final GuardDiagnosticProbe probe=GuardDiagnosticProbe.INSTANCE;
 @Override public void matrix(){}
 List<View> dlgViews(AlertDialog d){List<View> v=new ArrayList<>();collect(d.getWindow().getDecorView(),v);return v;}
 View exact(AlertDialog d,String label){for(View v:dlgViews(d))if(visibleText(v).equals(label))return v;return null;}
 boolean includes(AlertDialog d,String label){for(View v:dlgViews(d))if(visibleText(v).contains(label))return true;return false;}
 void say(boolean ok,String txt){assertTrue(txt,ok);System.out.println("DIAG-SAMPLE API"+Build.VERSION.SDK_INT+" PASS "+txt);}
 void tap(AlertDialog d,String lab){View v=need(exact(d,lab),lab);assertTrue(v.performClick());}
 void refresh(AlertDialog d){d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();shadowOf(android.os.Looper.getMainLooper()).idle();}
 String target="com.android.chrome";
 @Test public void isolatedHistoricalSample() throws Exception {
   probe.clear();
   // Only a synthetic configured rule. Actual permission, service bind and overlay unavailable.
   FocusStore fs=FocusStore.Companion.get(app());
   long ruleId=fs.saveRule(new Rule(0,target,"Browser fixture","WEB_DENY",30,10,0,0,127,true,false,"distraction.test"));
   say(ruleId>0,"synthetic selected rule saved");
   prefs().edit().putBoolean("consented",true).putBoolean("protection_enabled",true).commit();
   ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();layout(a,360,600);
   View actualStatus=need(prefix(a,"Protection · "),"current status");
   say(!visibleText(actualStatus).contains("Active enforcement")&&!visibleText(actualStatus).contains("Blocking now"),"configured rule without OS grant never establishes current enforcement");
   a.showProtectionDiagnostics();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);layout(a,360,600);
   say(exact(d,"Entry test off")!=null&&exact(d,"Start local test")!=null&&probe.getLatest()==null,"optional test off until fresh explicit action");
   say(includes(d,"Start a fresh test for each screen")&&includes(d,"wait two seconds")&&includes(d,"last result may refer to an earlier screen")&&includes(d,"not live blocking status"),"dialog instructs fresh per-screen test and labels stale result honestly");
   say(includes(d,"records no app names, content, timestamps or history"),"scope makes only a privacy-preserving reason available");
   tap(d,"Start local test");
   say(probe.getLatest()==GuardProbeReason.WAITING&&exact(d,"Last test result")!=null&&includes(d,"Waiting for a configured-app entry"),"actual Start creates one waiting result");
   ServiceController<GuardService> sc=Robolectric.buildService(GuardService.class).create();
   GuardService svc=sc.get();
   Method proof=GuardService.class.getDeclaredMethod("proof",String.class,List.class,boolean.class);proof.setAccessible(true);
   Rule testRule=new Rule(ruleId,target,"Browser fixture","WEB_DENY",30,10,0,0,127,true,false,"distraction.test");
   ((ShadowAccessibilityService)shadowOf(svc)).setWindows(Collections.<AccessibilityWindowInfo>emptyList());
   say(proof.invoke(svc,target,Collections.singletonList(testRule),true)==null,"actual production proof rejects missing-window fixture");
   refresh(d);
   say(probe.getLatest()==GuardProbeReason.WINDOW_COUNT&&includes(d,GuardProbeReason.WINDOW_COUNT.getMessage()),"only real diagnostic rejection reason, not an attachment");
   // The following are deliberately injected reasons, never an actual proof of retail browsing.
   probe.record(GuardProbeReason.SCREEN_NOT_MATCHED,true);refresh(d);
   say(includes(d,GuardProbeReason.SCREEN_NOT_MATCHED.getMessage()),"previous no-match reason visible");
   say(proof.invoke(svc,target,Collections.singletonList(testRule),false)==null,"later unknown window remains no proof");
   probe.inconclusiveSelectiveRecheck();refresh(d);
   say(probe.getLatest()==GuardProbeReason.SELECTIVE_RECHECK_INCONCLUSIVE&&includes(d,GuardProbeReason.SELECTIVE_RECHECK_INCONCLUSIVE.getMessage())&&!includes(d,GuardProbeReason.SCREEN_NOT_MATCHED.getMessage()),"inconclusive selective recheck replaces misleading earlier no-match reason");
   probe.record(GuardProbeReason.OVERLAY_ATTACHED,true);
   say(proof.invoke(svc,target,Collections.singletonList(testRule),false)==null,"unknown later window still fails proof even after injected historical attachment");
   probe.inconclusiveSelectiveRecheck();refresh(d);
   say(includes(d,"An interruption view attached during this test")&&probe.getLatest()==GuardProbeReason.OVERLAY_ATTACHED&&includes(d,"last result may refer to an earlier screen")&&includes(d,"not live blocking status"),"previous historical attachment retained but explicitly not current enforcement");
   tap(d,"Stop and clear test");
   say(probe.getLatest()==null&&exact(d,"Entry test off")!=null&&!includes(d,"An interruption view attached during this test"),"Stop clears only remembered result");
   probe.record(GuardProbeReason.OVERLAY_ATTACHED,true);
   say(probe.getLatest()==null,"disabled probe does not record later result");
   tap(d,"Start local test");
   say(probe.getLatest()==GuardProbeReason.WAITING&&exact(d,"Last test result")!=null&&!includes(d,"An interruption view attached during this test"),"fresh test cannot inherit preceding screen result");
   tap(d,"Stop and clear test");
   say(fs.rules().size()==1&&fs.rules().get(0).getId()==ruleId&&fs.rules().get(0).getEnabled(),"sample and recovery never modify configured rule");
   d.dismiss();stop(ctl);sc.destroy();probe.clear();
 }
}
