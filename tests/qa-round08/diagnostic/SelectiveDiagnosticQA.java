import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.app.AlertDialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.robolectric.android.controller.ActivityController;
import android.graphics.Rect;
import android.os.Build;
import android.os.PowerManager;
import android.view.accessibility.*;
import com.shaanguard.studyfocus.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.*;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.*;
import java.lang.reflect.*;
import java.util.*;

/** Production evaluate -> proof -> classifier -> latest, using authored accessibility windows.
 * No live retail apps, service binding, user browsing data or claimed Vivo / compositor behavior. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,qualifiers="w360dp-h640dp-port-mdpi")
public class SelectiveDiagnosticQA {
 static final String TARGET="com.google.android.youtube";
 static Rect RECT;
 static void put(GuardService s,String key,Object v)throws Exception{
   Field f=GuardService.class.getDeclaredField(key);f.setAccessible(true);f.set(s,v);
 }
 static AccessibilityNodeInfo node(String id,int origin,AccessibilityNodeInfo... cs){
   AccessibilityNodeInfo n=AccessibilityNodeInfo.obtain();
   n.setPackageName(TARGET);n.setVisibleToUser(true);n.setBoundsInScreen(RECT);
   if(id!=null)n.setViewIdResourceName(TARGET+":id/"+id);
   AccessibilityWindowInfo wi=AccessibilityWindowInfo.obtain();shadowOf(wi).setId(origin);shadowOf(n).setAccessibilityWindowInfo(wi);
   for(AccessibilityNodeInfo c:cs)shadowOf(n).addChild(c);
   return n;
 }
 static AccessibilityWindowInfo win(AccessibilityNodeInfo n){
   AccessibilityWindowInfo w=AccessibilityWindowInfo.obtain();ShadowAccessibilityWindowInfo sw=shadowOf(w);
   sw.setId(41);sw.setType(AccessibilityWindowInfo.TYPE_APPLICATION);sw.setActive(true);sw.setFocused(true);sw.setBoundsInScreen(RECT);sw.setRoot(n);return w;
 }
 GuardService s;Method eval;int cases=0;boolean candidate=Boolean.parseBoolean(System.getProperty("round08.candidate","true"));
 Rule clip=new Rule(1,TARGET,"Synthetic","SHORTS",30,10,0,0,127,true,false,"");
 GuardDiagnosticProbe probe=GuardDiagnosticProbe.INSTANCE;
 void sample(String name,AccessibilityNodeInfo root,boolean entry,boolean targetSignal,boolean probeOn,String expected)throws Exception{
   probe.clear();if(probeOn)probe.begin();
   ((ShadowAccessibilityService)shadowOf(s)).setWindows(Collections.singletonList(win(root)));
   put(s,"observed",TARGET);put(s,"byPkg",Collections.singletonMap(TARGET,Collections.singletonList(clip)));
   put(s,"subscriptionKnown",true);put(s,"granularListening",true);
   eval.invoke(s,false,entry,targetSignal,false);
   String actual=probe.getLatest()==null?"OFF":probe.getLatest().name();
   assertEquals(name,expected,actual);
   Field f=GuardService.class.getDeclaredField("view");f.setAccessible(true);assertNull(name+" must stay open",f.get(s));
   System.out.println("PASS API"+Build.VERSION.SDK_INT+" "+name+" reason="+actual+" view=null");cases++;
 }
 static View text(View v,String label){
   if(v.getVisibility()!=View.VISIBLE)return null;
   if(v instanceof TextView && label.contentEquals(((TextView)v).getText()))return v;
   if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View c=text(g.getChildAt(i),label);if(c!=null)return c;}}
   return null;
 }
 @Test public void actualDiagnosticControls()throws Exception{
   RECT=new Rect(0,0,360,600);probe.clear();
   ActivityController<MainActivity> ac=Robolectric.buildActivity(MainActivity.class).setup();
   ServiceController<GuardService> ctrl=Robolectric.buildService(GuardService.class).create();s=ctrl.get();
   AlertDialog d=null;
   try {
     FocusStore.Companion.get(s).getPrefs().edit().putBoolean("consented",true).putBoolean("protection_enabled",true).commit();
     ac.get().showProtectionDiagnostics();d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);View dialog=d.getWindow().getDecorView();
     View start=text(dialog,"Start local test");assertNotNull(start);assertTrue(start.performClick());assertSame(GuardProbeReason.WAITING,probe.getLatest());
     shadowOf(s.getSystemService(PowerManager.class)).setIsInteractive(true);put(null,"current",s);put(null,"connected",true);
     put(s,"observed",TARGET);put(s,"byPkg",Collections.singletonMap(TARGET,Collections.singletonList(clip)));put(s,"subscriptionKnown",true);put(s,"granularListening",true);
     ((ShadowAccessibilityService)shadowOf(s)).setWindows(Collections.singletonList(win(node(null,41,node("reel_watch_player",41),node(null,98)))));
     Method eval=GuardService.class.getDeclaredMethod("evaluate",boolean.class,boolean.class,boolean.class,boolean.class);eval.setAccessible(true);eval.invoke(s,false,true,false,false);
     String reason=candidate?"SELECTIVE_STRUCTURE_INCOMPLETE":"SCREEN_NOT_MATCHED";assertEquals(reason,probe.getLatest().name());
     d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
     assertNotNull(text(dialog,"Last test result"));assertNotNull(text(dialog,probe.getLatest().getMessage()));
     assertNotNull(text(dialog,"No current interruption is verified. Rules may act only when reliable window evidence is available."));
     View stop=text(dialog,"Stop and clear test");assertNotNull(stop);assertTrue(stop.performClick());assertNull(probe.getLatest());
     assertNotNull(text(dialog,"Entry test off"));assertNull(text(dialog,"Last test result"));
     System.out.println("PASS API"+Build.VERSION.SDK_INT+" real diagnostic controls: Start -> compiled incomplete screen -> Refresh/result, independent live status -> Stop and clear");
   }finally{if(d!=null)d.dismiss();probe.clear();put(null,"current",null);put(null,"connected",false);ctrl.destroy();ac.pause().stop().destroy();}
 }
 @Test public void compiledDecisions()throws Exception{
   RECT=new Rect(0,0,360,600);
   ServiceController<GuardService> ctrl=Robolectric.buildService(GuardService.class).create();s=ctrl.get();
   try {
     FocusStore.Companion.get(s).getPrefs().edit().putBoolean("consented",true).putBoolean("protection_enabled",true).commit();
     shadowOf(s.getSystemService(PowerManager.class)).setIsInteractive(true);
     put(null,"connected",true);put(null,"current",s);
     eval=GuardService.class.getDeclaredMethod("evaluate",boolean.class,boolean.class,boolean.class,boolean.class);eval.setAccessible(true);
     String incomplete=candidate?"SELECTIVE_STRUCTURE_INCOMPLETE":"SCREEN_NOT_MATCHED";
     sample("ordinary long video",node(null,41,node("watch_player",41)),true,false,true,"SCREEN_NOT_MATCHED");
     sample("unrecognized complete screen is NOT an affirmative allowed view",node(null,41,node("unknown_fixture",41)),true,false,true,"SCREEN_NOT_MATCHED");
     sample("incomplete mixed window, apparent player present",node(null,41,node("reel_watch_player",41),node(null,98)),true,false,true,incomplete);
     AccessibilityNodeInfo[] cs=new AccessibilityNodeInfo[96];for(int i=0;i<cs.length;i++)cs[i]=node(null,41);
     sample("declared tree exceeds node bound",node(null,41,cs),true,false,true,incomplete);
     AccessibilityNodeInfo deep=node(null,41);for(int i=0;i<13;i++)deep=node(null,41,deep);
     sample("tree exceeds depth bound",deep,false,true,true,incomplete);
     sample("departure/non-entry cannot overwrite remembered result",node(null,41,node(null,98)),false,false,true,"WAITING");
     sample("probe off remains empty even for incomplete tree",node(null,41,node(null,98)),true,false,false,"OFF");
     sample("fresh normal control after incomplete screen",node(null,41,node("watch_player",41)),false,true,true,"SCREEN_NOT_MATCHED");
     sample("wrong root/window is a separate failure",node(null,98),true,false,true,"WINDOW_ID_MISMATCH");
     // Seed a historical positive only to test evidence retention (not a real overlay attachment).
     probe.begin();probe.record(GuardProbeReason.OVERLAY_ATTACHED,true);
     ((ShadowAccessibilityService)shadowOf(s)).setWindows(Collections.singletonList(win(node(null,41,node(null,98)))));
     put(s,"observed",TARGET);put(s,"subscriptionKnown",true);put(s,"granularListening",true);
     eval.invoke(s,false,false,false,false);
     assertSame("non-entry partial sample cannot overwrite prior attachment",GuardProbeReason.OVERLAY_ATTACHED,probe.getLatest());
     probe.inconclusiveSelectiveRecheck();
     assertSame("unproven later window cannot erase prior attachment",GuardProbeReason.OVERLAY_ATTACHED,probe.getLatest());
     ((ShadowAccessibilityService)shadowOf(s)).setWindows(Collections.singletonList(win(node(null,41,node(null,98)))));
     put(s,"observed",TARGET);put(s,"subscriptionKnown",true);put(s,"granularListening",true);
     eval.invoke(s,false,false,true,false);
     assertEquals("proven new window with incomplete content IS a new result",incomplete,probe.getLatest().name());
     probe.clear();assertNull(probe.getLatest());probe.begin();assertSame(GuardProbeReason.WAITING,probe.getLatest());probe.clear();
     cases+=4;System.out.println("PASS API"+Build.VERSION.SDK_INT+" historical attached (injected) survives nonentry and uncertain departure; new target signal replaces it; clear/restart resets");
     AccessibilityNodeInfo player=node("reel_watch_player",41);
     assertTrue("positive policy unchanged",GranularClassifier.INSTANCE.classify(node(null,41,player),RECT,TARGET,Collections.singletonList(clip)).getClip());
     System.out.println("PASS API"+Build.VERSION.SDK_INT+" positive same-window player matched in direct classifier control; no overlay claim");
     System.out.println("CASES "+(cases+1)+" synthetic checks");
   }finally{probe.clear();put(null,"connected",false);put(null,"current",null);ctrl.destroy();}
 }
}
