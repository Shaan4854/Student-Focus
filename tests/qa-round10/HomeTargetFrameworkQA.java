import android.graphics.Rect;
import android.os.Build;
import android.view.accessibility.AccessibilityNodeInfo;
import com.shaanguard.studyfocus.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,qualifiers="w360dp-h600dp-port-mdpi")
public class HomeTargetFrameworkQA {
  static final String Y="com.google.android.youtube";
  final Rect area=new Rect(0,0,360,600), good=new Rect(8,530,80,590);
  GuardService service;
  int cases,errorsToPolicy;
  final boolean baseline=Boolean.getBoolean("r10.baseline");
  AccessibilityNodeInfo n(String name,Rect r,AccessibilityNodeInfo... children){
    return AndroidProofOriginQA.node(Y,name,r,children);
  }
  AccessibilityNodeInfo tab(String name,Rect rect,boolean selected){
    AccessibilityNodeInfo t=n(name,rect);t.setSelected(selected);return t;
  }
  AccessibilityNodeInfo feed(){
    AccessibilityNodeInfo f=n("body_feed",new Rect(0,0,360,524));f.setScrollable(true);return f;
  }
  void testCase(String name,boolean home,boolean old,boolean clip,AccessibilityNodeInfo... children) throws Exception {
    Rule h=AndroidProofOriginQA.rule(Y,"YT_HOME","");Rule sh=AndroidProofOriginQA.rule(Y,"SHORTS","");
    Object proof=AndroidProofOriginQA.evalChecks(service,Y,Arrays.asList(h,sh),false,AndroidProofOriginQA.win(n(null,area,children)));
    assertNotNull("expected complete window proof: "+name,proof);
    GranularClassifier.Match r=AndroidProofOriginQA.match(proof);
    assertEquals(name+" home",baseline?old:home,r.getHome());
    assertEquals(name+" clip",clip,r.getClip());assertNull(name+" other rule",r.getRule());
    if(home!=r.getHome()) errorsToPolicy++;
    System.out.println("R10 api="+Build.VERSION.SDK_INT+" "+name+" home="+r.getHome()+" clip="+r.getClip());cases++;
  }
  @Test public void compiledWindowProofWithAuthoredHomeTargets() throws Exception {
    service=Robolectric.buildService(GuardService.class).create().get();
    try{
      AndroidProofOriginQA.proof=GuardService.class.getDeclaredMethod("proof",String.class,List.class,boolean.class);
      AndroidProofOriginQA.proof.setAccessible(true);AndroidProofOriginQA.full=area;
      testCase("regular-bottom",true,true,false,tab("home_tab",good,true),feed());
      testCase("residual-slice",false,true,false,tab("home_tab",new Rect(42,550,44,552),true),feed());
      testCase("oversized-pane",false,true,false,tab("home_tab",new Rect(area),true),feed());
      testCase("center-content",false,true,false,tab("home_tab",new Rect(153,346,203,384),true),feed());
      testCase("active-transition-duplicates",false,true,false,tab("home_tab",good,true),tab("home_tab",new Rect(8,30,68,90),true),feed());
      testCase("upper-rail-only-not-enough",false,false,false,tab("home_tab",new Rect(8,30,68,90),true),feed());
      testCase("known-watch-does-not-trigger",false,false,false,tab("home_tab",good,true),n("watch_player",new Rect(0,0,350,260)),feed());
      testCase("known-shorts-distinct",false,false,true,tab("shorts_tab",good,true),n("reel_watch_player",area));
      testCase("conflict-ignored",false,false,false,tab("home_tab",good,true),n("reel_watch_player",area),feed());
      testCase("unselected",false,false,false,tab("home_tab",good,false),feed());
      assertEquals(10,cases);assertEquals(baseline?4:0,errorsToPolicy);
      System.out.println("R10-FRAMEWORK api="+Build.VERSION.SDK_INT+" outcomes="+(cases-errorsToPolicy)+"/"+cases+" baseline="+baseline);
    } finally{service.onDestroy();}
  }
}
