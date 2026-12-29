import android.app.Application;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Build;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import com.shaanguard.studyfocus.MainActivity;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** Actual Activity, its clickable native navigation views and their accessibility nodes.
 * No synthetic accessibility events, OCR, voice-control engine or physical handset. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,qualifiers="en-rUS-w320dp-h533dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TabNameQA {
  static final String[][] WORDS={{"Today","Now"},{"Rules","Apps"},{"Focus","Timer","Time"},{"Plan"},{"Insights","Stats"}};
  int checked=0, mismatches=0, shortChecks=0, selectedShort=0;
  Set<String> alternatives=new TreeSet<>(), phasesWithWrongName=new TreeSet<>(), phasesWithShorts=new TreeSet<>();
  boolean candidate=Boolean.getBoolean("qa.fixed");
  String ctx;
  void td(View v, List<TextView> out){
    if(v.getVisibility()!=View.VISIBLE)return;
    if(v instanceof TextView && v.getImportantForAccessibility()==View.IMPORTANT_FOR_ACCESSIBILITY_NO &&
       v.getParent() instanceof View && ((View)v.getParent()).isClickable())out.add((TextView)v);
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)td(g.getChildAt(i),out);}
  }
  TextView[] tabs(MainActivity a){
    List<TextView> found=new ArrayList<>();td(a.getWindow().getDecorView(),found);
    TextView[] result=new TextView[WORDS.length];
    for(int i=0;i<WORDS.length;i++){
      List<String> expected=Arrays.asList(WORDS[i]);int matches=0;
      for(TextView v:found)if(expected.contains(v.getText().toString())){result[i]=v;matches++;}
      assertEquals(ctx+" unique tab, located by visible word "+expected,1,matches);
    }
    return result;
  }
  void layout(MainActivity a,int w,int h){
    View d=a.getWindow().getDecorView();
    for(int i=0;i<3;i++){
      Shadows.shadowOf(Looper.getMainLooper()).idle();
      d.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY)); d.layout(0,0,w,h);
    }
  }
  void check(MainActivity a, String phase, int selected, boolean settled, boolean fullRequired){
    TextView[] labels=tabs(a);
    for(int i=0;i<labels.length;i++){
      TextView label=labels[i]; View root=(View)label.getParent(); String shown=label.getText().toString(),full=WORDS[i][0];
      AccessibilityNodeInfo node=root.createAccessibilityNodeInfo();
      String actual=String.valueOf(node.getContentDescription());
      assertEquals(ctx+" "+phase,root.getContentDescription().toString(),actual);
      assertEquals(ctx+" "+phase+" selected node "+full,selected==i,node.isSelected());
      assertTrue(node.isClickable());assertTrue(node.isFocusable()); // Actual click target owns name.
      boolean shortened=!shown.equals(full);
      if(shortened){alternatives.add(shown);shortChecks++;if(selected==i)selectedShort++;phasesWithShorts.add(phase);}
      if(fullRequired)assertFalse(ctx+" "+phase+" normal/wide should show "+full,shortened);
      String expected=shown+(shortened?", "+full:"")+(selected==i?", current tab":"");
      if(!expected.equals(actual)){mismatches++;phasesWithWrongName.add(phase);}
      if(settled){
        assertTrue(ctx+" measured tap target "+full,root.getWidth()>=48&&root.getHeight()>=48);
        // The host display stays 320dp wide. The deliberately wider, same-shell
        // manual re-layout below is meaningful for local geometry/labels only.
        if(!phase.equals("expanded")){
          Rect visible=new Rect();assertTrue(ctx+" visible tab "+full,root.getGlobalVisibleRect(visible));
          assertTrue(ctx+" completely visible tap target "+full,
                     visible.width()==root.getWidth()&&visible.height()==root.getHeight());
        }
        assertEquals("visible word stays in one line "+shown,1,label.getLineCount());
      }
      checked++;
      System.out.println("TAB|"+ctx+"|"+phase+"|"+i+"|"+shown+"|"+actual+"|"+node.isSelected()+"|"+root.getWidth()+"|"+root.getHeight());
    }
  }
  void choose(MainActivity a,int i){assertTrue(((View)tabs(a)[i].getParent()).performClick());}
  void one(String style,boolean night,boolean allClicks){
    Application app=RuntimeEnvironment.getApplication();
    RuntimeEnvironment.setFontScale(2f);
    app.getSharedPreferences("focus_settings",0).edit().putString("theme_style",style).putBoolean("dark",night).putBoolean("reduce_motion",true).commit();
    ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=c.get();
    ctx=style+"-"+(night?"midnight":"daylight");
    assertEquals(2f,a.getResources().getConfiguration().fontScale,0.001f);
    check(a,"initial",0,false,false);
    layout(a,320,533);check(a,"compact",0,true,false);
    int chosen=0;
    for(int i:allClicks?new int[]{1,2,3,4,0}:new int[]{4}){
      choose(a,i);chosen=i;check(a,"afterClick",i,false,false);
      layout(a,320,533);check(a,"afterClickSettled",i,true,false);
    }
    if(chosen!=4){choose(a,4);chosen=4;}
    // Resize the same shell in-place without changing settings or recreating its clickable nodes.
    View same=(View)tabs(a)[4].getParent();
    layout(a,700,533);assertSame(same,tabs(a)[4].getParent());check(a,"expanded",4,true,true);
    layout(a,320,533);assertSame(same,tabs(a)[4].getParent());check(a,"narrowAgain",4,true,false);
    if(allClicks){
      // Below the app's 320dp supported test viewport: label-only stress,
      // not a 260dp hit-size or visual-fit claim.
      layout(a,260,533);check(a,"narrowStressWordsOnly",4,false,false);
      choose(a,1);check(a,"narrowStressSelectionOnly",1,false,false);
    }
    c.pause().stop().destroy();
    if(allClicks){
      RuntimeEnvironment.setFontScale(1f);
      ActivityController<MainActivity> restored=Robolectric.buildActivity(MainActivity.class).setup();
      MainActivity normal=restored.get(); layout(normal,320,533);
      assertEquals(1f,normal.getResources().getConfiguration().fontScale,0.001f);
      check(normal,"restoredFont",0,true,true);restored.pause().stop().destroy();
    }
  }
  @Test public void namesFollowWhatStudentsSee(){
    for(String s:new String[]{"orbit","paper","koi","signal","after","pop"})
      for(boolean night:new boolean[]{false,true})one(s,night,s.equals("orbit"));
    assertTrue("fixture must exercise shortened visible captions",shortChecks>0);
    assertTrue("fixture must exercise selected shortened targets",selectedShort>0);
    assertTrue(phasesWithShorts.containsAll(Arrays.asList("compact","afterClick","narrowAgain")));
    System.out.println("SUMMARY|api="+Build.VERSION.SDK_INT+"|candidate="+candidate+"|matched="+(checked-mismatches)+"/"+checked+"|nameMismatches="+mismatches+"|shortChecks="+shortChecks+"|selectedShort="+selectedShort+"|shortWords="+alternatives+"|mismatchPhases="+phasesWithWrongName);
    if(candidate)assertEquals("visible label first, full identity and selection retained",0,mismatches);
    else {
      assertEquals("R06 misses exactly the shortened labels",shortChecks,mismatches);
      assertTrue(phasesWithWrongName.containsAll(Arrays.asList("compact","afterClick","narrowAgain")));
    }
  }
}
