import android.accessibilityservice.*;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Rect;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import com.shaanguard.studyfocus.Rule;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** End-to-end consent, saved browser rules, attached stop panels and user-controlled recovery.
 * Synthetic public domains and authored Android binder windows; real production Activity, service and SQLite. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={WebRulesJourneyQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class WebRulesJourneyQA {
 enum App {
   CH("com.android.chrome","Fixture Chrome","url_bar","toolbar"),
   EDGE("com.microsoft.emmx","Fixture Edge","url_bar","toolbar"),
   FF("org.mozilla.firefox","Fixture Firefox","mozac_browser_toolbar_url_view","mozac_browser_toolbar");
   final String pkg,label,id,toolbar; App(String p,String l,String i,String t){pkg=p;label=l;id=i;toolbar=t;}
 }
 enum Page { BAR, EDIT, ABSENT, DUPLICATE, MARKED, PAGE_BODY }
 static App front; static Page page; static String address; static AccessibilityServiceInfo info;
 final SelectiveJourneyQA f=new SelectiveJourneyQA();
 ActivityController<MainActivity> ac; MainActivity a;
 static AccessibilityNodeInfo node(App app,String id,Rect bounds,AccessibilityNodeInfo...kids){
   return SelectiveJourneyQA.node(app.pkg,id,bounds,kids);
 }
 static AccessibilityNodeInfo root(){
   if(front==null)return null;
   Rect full=new Rect(0,0,360,620),box=new Rect(27,10,330,48),bar=new Rect(0,0,360,60);
   if(page==Page.ABSENT)return node(front,null,full);
   AccessibilityNodeInfo field=node(front,front.id,box); CharSequence val=address;
   if(page==Page.MARKED){
     android.text.SpannableString marked=new android.text.SpannableString(address);
     marked.setSpan(new android.text.style.ForegroundColorSpan(0xff222222),0,address.length(),33);
     int left=address.indexOf("://")+3,end=address.indexOf('/',left);assertTrue(end>left);
     marked.setSpan(new android.text.style.ForegroundColorSpan(0xff777777),left,end,33);val=marked;
   }
   field.setText(val);
   if(page==Page.EDIT){field.setEditable(true);field.setFocused(true);}
   AccessibilityNodeInfo toolbar=node(front,front.toolbar,bar,field);
   if(page==Page.PAGE_BODY){
     AccessibilityNodeInfo body=node(front,"fixture_content",full,toolbar);body.setClassName("android.webkit.WebView");
     return node(front,null,full,body);
   }
   if(page==Page.DUPLICATE){
     AccessibilityNodeInfo second=node(front,front.id,box);second.setText("https://ordinary.example/");
     return node(front,null,full,toolbar,node(front,front.toolbar,bar,second));
   }
   return node(front,null,full,toolbar);
 }
 @Implements(AccessibilityService.class) public static class Binder extends ShadowAccessibilityService{
   @Implementation protected AccessibilityServiceInfo getServiceInfo(){return info;}
   @Implementation protected void setServiceInfo(AccessibilityServiceInfo next){info=next;}
   @Implementation protected AccessibilityNodeInfo getRootInActiveWindow(){return root();}
   @Override @Implementation protected List<AccessibilityWindowInfo> getWindows(){
     return front==null?Collections.emptyList():Collections.singletonList(SelectiveJourneyQA.window(root(),41,AccessibilityWindowInfo.TYPE_APPLICATION));
   }
 }
 void settle()throws Exception{f.idle();f.flush();f.flush();}
 void install(App x,int uid)throws Exception{
   PackageManager pm=f.g.getPackageManager();PackageInfo p=new PackageInfo();p.packageName=x.pkg;
   p.applicationInfo=new ApplicationInfo();p.applicationInfo.packageName=x.pkg;p.applicationInfo.enabled=true;
   p.applicationInfo.uid=uid;p.applicationInfo.flags|=ApplicationInfo.FLAG_SYSTEM;p.applicationInfo.nonLocalizedLabel=x.label;
   shadowOf(pm).installPackage(p);
   ResolveInfo ri=new ResolveInfo();ri.activityInfo=new ActivityInfo();ri.activityInfo.packageName=x.pkg;
   ri.activityInfo.name=x.pkg+".FixtureMain";ri.activityInfo.applicationInfo=pm.getApplicationInfo(x.pkg,0);ri.nonLocalizedLabel=x.label;
   shadowOf(pm).addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),ri);
 }
 @Before public void setup()throws Exception{
   front=null;page=Page.ABSENT;address="";info=new AccessibilityServiceInfo();
   info.eventTypes=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED|AccessibilityEvent.TYPE_WINDOWS_CHANGED;
   SelectiveJourneyQA.AREA=new Rect(0,0,360,620);
   f.ctl=Robolectric.buildActivity(Activity.class).setup().visible();f.idle();
   f.sc=Robolectric.buildService(GuardService.class).create();f.g=f.sc.get();f.store=FocusStore.Companion.get(f.g);
   int uid=14505;for(App x:App.values())install(x,uid++);
   f.store.getPrefs().edit().putLong("pause_until_wall",0).putBoolean("consented",true).putBoolean("protection_enabled",true).commit();
   f.store.clearRules();f.store.clearInterventions();
   shadowOf(f.g.getSystemService(PowerManager.class)).setIsInteractive(true);
   Method m=GuardService.class.getDeclaredMethod("onServiceConnected");m.setAccessible(true);m.invoke(f.g);
   assertEquals(System.getProperty("timer.qa.locale").substring(0,2),f.g.getResources().getConfiguration().getLocales().get(0).getLanguage());
   assertEquals(Integer.parseInt(System.getProperty("web.qa.sdk")),Build.VERSION.SDK_INT);settle();
   ac=Robolectric.buildActivity(MainActivity.class,new Intent(f.g,MainActivity.class).putExtra("tab","rules")).setup().visible().windowFocusChanged(true);a=ac.get();settle();
 }
 @After public void end(){try{if(ac!=null)ac.pause().stop().destroy();}finally{f.end();}}
 <T extends View> T find(View v,Class<T> c,String desc){
   if(c.isInstance(v)&&(desc==null||desc.contentEquals(v.getContentDescription()==null?"":v.getContentDescription())))return c.cast(v);
   if(v instanceof ViewGroup){ViewGroup p=(ViewGroup)v;for(int i=0;i<p.getChildCount();i++){T x=find(p.getChildAt(i),c,desc);if(x!=null)return x;}}return null;
 }
 void press(View v)throws Exception{
   assertNotNull("expected an existing control",v);while(!v.isClickable()){assertTrue(v.getParent() instanceof View);v=(View)v.getParent();}
   assertTrue(v.isShown());assertTrue(v.performClick());settle();
 }
 static final String ALLOW="WEB_ALLOW", DENY="WEB_DENY", CONSENT="Allow local comparison of the visible address bar for this rule";
 static String choiceLabel(String mode){return (mode.equals(ALLOW)?"Study sites only":"Block listed sites")+" · experimental";}
 EditText target(View v){if(v instanceof EditText && "example.org, school.edu".contentEquals(((EditText)v).getHint()==null?"":((EditText)v).getHint()))return(EditText)v;
   if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){EditText e=target(g.getChildAt(i));if(e!=null)return e;}}return null;}
 AlertDialog draft(App app,String mode,String value)throws Exception{
   press(f.text(a.getWindow().getDecorView(),"Add an app rule"));
   AlertDialog picker=ShadowAlertDialog.getLatestAlertDialog();assertTrue(picker.isShowing());
   Field jobs=MainActivity.class.getDeclaredField("workers");jobs.setAccessible(true);
   ((ExecutorService)jobs.get(a)).submit(()->{}).get(8,TimeUnit.SECONDS);settle();
   View pd=picker.getWindow().getDecorView();EditText search=find(pd,EditText.class,"Search selectable apps");assertNotNull(search);search.setText(app.pkg);settle();
   ListView list=find(pd,ListView.class,null);assertEquals("picker exposes this preinstalled fixture",1,list.getCount());
   assertTrue(list.performItemClick(list.getAdapter().getView(0,null,list),0,list.getItemIdAtPosition(0)));settle();
   AlertDialog editor=ShadowAlertDialog.getLatestAlertDialog();assertNotSame(picker,editor);assertTrue(editor.isShowing());
   Spinner choice=find(editor.getWindow().getDecorView(),Spinner.class,"Rule behavior");assertNotNull(choice);
   int index=-1;for(int i=0;i<choice.getCount();i++)if(choiceLabel(mode).equals(choice.getItemAtPosition(i)))index=i;
   assertTrue("app-specific mode offered",index>=0);choice.setSelection(index);settle();assertEquals(choiceLabel(mode),choice.getSelectedItem());
   EditText field=target(editor.getWindow().getDecorView());assertNotNull(field);field.setText(value);settle();return editor;
 }
 long commit(App app,String mode,String value,AlertDialog editor)throws Exception{
   CheckBox box=(CheckBox)f.text(editor.getWindow().getDecorView(),CONSENT);assertNotNull(box);assertFalse("separate consent is initially off",box.isChecked());
   box.performClick();settle();assertTrue(box.isChecked());press(editor.getButton(AlertDialog.BUTTON_POSITIVE));assertFalse(editor.isShowing());
   Rule r=f.store.rules().stream().filter(x->x.getPackageName().equals(app.pkg)&&x.getMode().equals(mode)&&x.getTarget().equals(value)).findFirst().get();
   assertTrue(r.getEnabled());assertEquals(app.label,r.getLabel());return r.getId();
 }
 long save(App app,String mode,String value)throws Exception{return commit(app,mode,value,draft(app,mode,value));}
 void signal(App x,Page p,String url,int type)throws Exception{
   front=x;page=p;address=url;AccessibilityEvent e=AccessibilityEvent.obtain(type);e.setPackageName(x.pkg);f.g.onAccessibilityEvent(e);
   f.idle();if(type!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)f.advance(230);settle();
 }
 void enter(App x,Page p,String s)throws Exception{signal(x,p,s,AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);}
 void change(App x,Page p,String s)throws Exception{signal(x,p,s,AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);}
 View visible(App x)throws Exception{f.shown("Your website rule is on for "+x.label+".");f.shown(SelectiveJourneyQA.PAUSE);return f.panel();}
 void released(View old)throws Exception{f.absent();assertFalse(old.isAttachedToWindow());}
 @Test public void perRuleConsentIsRequiredAndCancellingLeavesBrowserUntouched()throws Exception{
   AlertDialog pending=draft(App.CH,DENY,"games.example");press(pending.getButton(AlertDialog.BUTTON_POSITIVE));
   assertTrue(pending.isShowing());assertTrue(f.store.rules().isEmpty());press(pending.getButton(AlertDialog.BUTTON_NEGATIVE));
   enter(App.CH,Page.BAR,"https://games.example/play");f.absent();f.checkCount(0);
   save(App.CH,DENY,"games.example");enter(App.CH,Page.BAR,"https://games.example/play");visible(App.CH);f.checkCount(1);
 }
 @Test public void denyFollowsActualHostNotPageBodyPathQueryOrEditing()throws Exception{
   save(App.CH,DENY,"games.example");enter(App.CH,Page.BAR,"https://study.example/read?next=https://games.example/play");f.absent();
   change(App.CH,Page.BAR,"https://m.games.example/arcade");View first=visible(App.CH);
   change(App.CH,Page.EDIT,"https://games.example/typed");released(first);
   change(App.CH,Page.DUPLICATE,"https://games.example/");f.absent();
   change(App.CH,Page.PAGE_BODY,"https://games.example/");f.absent();
   change(App.CH,Page.BAR,"https://games.example.org/play");f.absent();f.checkCount(1);
   change(App.CH,Page.BAR,"https://games.example/confirmed");visible(App.CH);f.tap(SelectiveJourneyQA.PAUSE);f.absent();
   enter(App.CH,Page.BAR,"https://games.example/");f.absent();f.checkCount(2);
 }
 @Test public void twoStudyListsUnionAndExplicitDenyWinsWithoutAffectingAnotherBrowser()throws Exception{
   save(App.CH,ALLOW,"school.example");save(App.CH,ALLOW,"art.example");save(App.CH,DENY,"arcade.school.example");
   enter(App.CH,Page.BAR,"https://science.school.example/");f.absent();change(App.CH,Page.BAR,"https://art.example/draw");f.absent();
   change(App.CH,Page.BAR,"https://arcade.school.example/");View one=visible(App.CH);
   change(App.CH,Page.BAR,"https://school.example/");released(one);
   change(App.CH,Page.BAR,"https://other.example/");View two=visible(App.CH);
   enter(App.EDGE,Page.BAR,"https://other.example/");released(two);f.checkCount(2);
 }
 @Test public void firefoxRequiresMarkedDisplayedDomainNotPlainURLOrSearchText()throws Exception{
   save(App.FF,ALLOW,"school.example");enter(App.FF,Page.BAR,"https://other.example/lesson");f.absent();
   change(App.FF,Page.BAR,"other.example");f.absent();
   change(App.FF,Page.MARKED,"https://other.example/lesson");View blocked=visible(App.FF);
   change(App.FF,Page.MARKED,"https://school.example/lesson");released(blocked);
   change(App.FF,Page.EDIT,"school supplies");f.absent();f.checkCount(1);
 }
 @Test public void disablingEdgeRuleLeavesSameDomainRuleOnChromeAndOldActionCannotPauseIt()throws Exception{
   save(App.CH,DENY,"games.example");save(App.EDGE,ALLOW,"school.example");
   enter(App.EDGE,Page.BAR,"https://games.example/");View old=visible(App.EDGE);View stale=f.text(old,SelectiveJourneyQA.PAUSE);
   enter(App.CH,Page.BAR,"https://games.example/");View current=visible(App.CH);assertFalse(old.isAttachedToWindow());
   stale.performClick();settle();assertSame(current,visible(App.CH));enter(App.CH,Page.BAR,"https://art.example/");released(current);
   press(f.text(a.getWindow().getDecorView(),App.EDGE.label));AlertDialog ed=ShadowAlertDialog.getLatestAlertDialog();assertTrue(ed.isShowing());
   CheckBox enabled=(CheckBox)f.text(ed.getWindow().getDecorView(),"Rule enabled");assertTrue(enabled.isChecked());enabled.performClick();
   settle();assertFalse(enabled.isChecked());press(ed.getButton(AlertDialog.BUTTON_POSITIVE));assertFalse(ed.isShowing());
   for(Rule r:f.store.rules())assertEquals(r.getPackageName().equals(App.CH.pkg),r.getEnabled());
   enter(App.EDGE,Page.BAR,"https://games.example/");f.absent();
   enter(App.CH,Page.BAR,"https://games.example/");visible(App.CH);f.checkCount(3);
 }
}
