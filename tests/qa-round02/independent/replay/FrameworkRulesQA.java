import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import org.junit.Test;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import static org.junit.Assert.*;
import java.util.*;import com.shaanguard.studyfocus.*;
/** Instrumented Android framework classes in a JVM; an explicit synthetic tree, not a retail app. */
@RunWith(RobolectricTestRunner.class) @Config(sdk={30,35})
public class FrameworkRulesQA {
 final Rect full=new Rect(0,0,1080,1920), toolbar=new Rect(0,0,1080,190), field=new Rect(30,16,940,165);
 AccessibilityNodeInfo n(String pkg,String id,Rect r,AccessibilityNodeInfo...children){
  AccessibilityNodeInfo n=AccessibilityNodeInfo.obtain();n.setPackageName(pkg);n.setClassName("android.widget.FrameLayout");n.setVisibleToUser(true);n.setViewIdResourceName(pkg+":id/"+id);n.setBoundsInScreen(r);
  for(AccessibilityNodeInfo c:children)Shadows.shadowOf(n).addChild(c);return n;
 }
 Rule rule(String pkg,String mode,String target){return new Rule(37L,pkg,"",mode,30,10,0,0,127,true,false,target);}
 Long match(String p,AccessibilityNodeInfo tree,Rule r){return GranularClassifier.INSTANCE.classify(tree,full,p,Collections.singletonList(r)).getRule();}
 @Test public void firefoxMustDistinguishOriginFromSearch(){
  String p="org.mozilla.firefox",url="https://example.org/lesson";Rule r=rule(p,"WEB_DENY","example.org");
  for(int mode=0;mode<5;mode++){
   AccessibilityNodeInfo a=n(p,"mozac_browser_toolbar_url_view",field);a.setClassName("android.widget.TextView");
   SpannableString s=new SpannableString(url);if(mode!=0)s.setSpan(new ForegroundColorSpan(0xffaaaaaa),0,url.length(),33);
   if(mode==2||mode==3)s.setSpan(new ForegroundColorSpan(0xff111111),8,19,33);
   if(mode==4)s.setSpan(new ForegroundColorSpan(0xff111111),20,url.length(),33);
   a.setText(mode==0?url:s);
   if(mode==3)a.setFocused(true);
   AccessibilityNodeInfo tr=n(p,"root",full,n(p,"mozac_browser_toolbar",toolbar,a));
   assertEquals("case "+mode,mode==2?Long.valueOf(37L):null,match(p,tr,r));
  }
 }
 @Test public void ordinaryChromeOrUncertainUIIsNotACommittedDomain(){
  String p="com.android.chrome";Rule r=rule(p,"WEB_DENY","example.org");
  for(int mode=0;mode<5;mode++){
   AccessibilityNodeInfo a=n(p,"url_bar",field);a.setText(mode==1?"https://example.com/?r=example.org":"https://example.org/");
   if(mode==2)a.setEditable(true);
   AccessibilityNodeInfo b=n(p,mode==3?"article":"toolbar",toolbar,a);
   AccessibilityNodeInfo tr= mode==4?n(p,"root",full,b,n(p,"url_bar",field)):n(p,"root",full,b);
   assertEquals("case "+mode,mode==0?Long.valueOf(37L):null,match(p,tr,r));
  }
 }
}
