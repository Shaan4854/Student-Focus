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
public class SelectedHomeFrameworkQA {
  private static final String Y="com.google.android.youtube";
  private GuardService service;
  private int count=0,changed=0;
  private boolean baseline;
  private Rect a,nav,box,label,shortFeed,watch;
  private Rule deny,allow,home,shorts;
  private AccessibilityNodeInfo node(String name,Rect bounds,AccessibilityNodeInfo... children) {
    return AndroidProofOriginQA.node(Y,name,bounds,children);
  }
  private AccessibilityNodeInfo tab(String name,boolean selected) {
    AccessibilityNodeInfo n=node(name,nav);n.setSelected(selected);return n;
  }
  private AccessibilityNodeInfo card(String s){
    AccessibilityNodeInfo l=node("channel_handle",label);l.setText(s);return node("video_owner",box,l);
  }
  private AccessibilityNodeInfo feed(Rect bounds,boolean scroll) {
    AccessibilityNodeInfo f=node("body_feed",bounds);f.setScrollable(scroll);return f;
  }
  private void test(String name,List<Rule> rules,boolean clip,boolean isHome,Long want,Long old,AccessibilityNodeInfo... tree) throws Exception {
    Object proof=AndroidProofOriginQA.evalChecks(service,Y,rules,false,AndroidProofOriginQA.win(node(null,a,tree)));
    GranularClassifier.Match r=AndroidProofOriginQA.match(proof);
    assertEquals(name+" clip",clip,r.getClip());assertEquals(name+" home",isHome,r.getHome());
    assertEquals(name+" creator rule",baseline?old:want,r.getRule());count++;
    if(!Objects.equals(want,r.getRule()))changed++;
    System.out.println("R09-PROOF api="+Build.VERSION.SDK_INT+" "+name+" actual="+r);
  }
  private Rule rule(long id,String mode,String target){
    return new Rule(id,Y,"Fixture",mode,30,10,0,0,127,true,false,target);
  }
  @Test public void privateProductionWindowProofHandlesHomeListingContext() throws Exception {
    baseline=Boolean.getBoolean("r09.baseline");
    service=Robolectric.buildService(GuardService.class).create().get();
    try {
      AndroidProofOriginQA.proof=GuardService.class.getDeclaredMethod("proof",String.class,List.class,boolean.class);
      AndroidProofOriginQA.proof.setAccessible(true);
      deny=rule(32L,"YT_DENY","@offtopic");allow=rule(33L,"YT_ALLOW","@mathclass");
      home=rule(34L,"YT_HOME","");shorts=rule(35L,"SHORTS","");
      a=new Rect(0,0,360,600);nav=new Rect(8,530,82,590);box=new Rect(10,308,325,432);
      label=new Rect(35,324,250,376);shortFeed=new Rect(3,310,350,480);watch=new Rect(0,10,360,230);
      AndroidProofOriginQA.full=a;
      test("selected-home-card-deny",Arrays.asList(deny),false,false,null,32L,tab("home_tab",true),card("@offtopic"));
      test("selected-home-card-allowlist",Arrays.asList(allow),false,false,null,33L,tab("home_tab",true),card("@offtopic"));
      test("nonscrollable-feed-not-owner",Arrays.asList(allow),false,false,null,33L,tab("home_tab",true),feed(a,false),card("@offtopic"));
      test("compact-feed-neither-home-nor-owner",Arrays.asList(allow,home),false,false,null,33L,tab("home_tab",true),feed(shortFeed,true),card("@offtopic"));
      test("home-with-proven-feed-only",Arrays.asList(allow,home),false,true,null,null,tab("home_tab",true),feed(a,true),card("@offtopic"));
      test("selected-home-genuine-watch-deny",Arrays.asList(deny),false,false,32L,32L,tab("home_tab",true),node("watch_player",watch),card("@offtopic"));
      test("selected-home-genuine-watch-permit",Arrays.asList(allow),false,false,null,null,tab("home_tab",true),node("watch_player",watch),card("@mathclass"));
      test("selected-home-genuine-watch-restrict",Arrays.asList(allow),false,false,33L,33L,tab("home_tab",true),node("watch_player",watch),card("@offtopic"));
      test("dedicated-shorts-independent",Arrays.asList(shorts,deny),true,false,32L,32L,tab("shorts_tab",true),node("reel_watch_player",a),card("@offtopic"));
      test("home-plus-conflicting-dedicated-viewer",Arrays.asList(shorts,deny),false,false,null,null,tab("home_tab",true),node("reel_watch_player",a),card("@offtopic"));
      test("owner-alone-unchanged",Arrays.asList(deny),false,false,32L,32L,card("@offtopic"));
      test("unselected-tab-irrelevant",Arrays.asList(deny),false,false,32L,32L,tab("home_tab",false),card("@offtopic"));
      // An offset landscape-shaped authored logical area; not a physical rotation test.
      a=new Rect(40,60,640,420);nav=new Rect(48,70,108,130);box=new Rect(225,240,565,360);label=new Rect(236,253,460,310);
      AndroidProofOriginQA.full=a;
      test("offset-side-home-listing",Arrays.asList(deny),false,false,null,32L,tab("home_tab",true),card("@offtopic"));
      assertEquals(13,count);assertEquals(baseline?5:0,changed);
      System.out.println("R09-SUMMARY api="+Build.VERSION.SDK_INT+" expected-outcomes="+(count-changed)+"/"+count+" baseline="+baseline);
    } finally {service.onDestroy();}
  }
}
