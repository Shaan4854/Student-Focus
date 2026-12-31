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

/** Authored fixture identities and trees, not observed retail structures. No private text.
 * The reused R24 helper supplies node builders and assertions, not its YouTube setup/rules. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={SocialJourneyQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class SocialJourneyQA {
 enum App {
   IG("com.instagram.android","Studio Photo","clips_viewer_view_pager","Block Reels · experimental"),
   FB("com.facebook.katana","Studio Social","reels_viewer_pager","Block Reels · experimental"),
   SC("com.snapchat.android","Studio Camera","spotlight_view_pager","Block Spotlight · experimental");
   final String pkg,label,id,choice;
   App(String p,String l,String i,String c){pkg=p;label=l;id=i;choice=c;}
 }
 enum Page { FEED, PLAYER, CHAT_OVER_PLAYER, INLINE, FOREIGN_MARKER, FOCUS_EDIT, UNKNOWN }
 static App front; static Page page; static AccessibilityServiceInfo info;
 final SelectiveJourneyQA f=new SelectiveJourneyQA();
 ActivityController<MainActivity> ac; MainActivity a;
 static AccessibilityNodeInfo node(App app,String id,Rect bounds,AccessibilityNodeInfo...kids){
   return SelectiveJourneyQA.node(app.pkg,id,bounds,kids);
 }
 static AccessibilityNodeInfo root(){
   if(front==null)return null;
   Rect full=new Rect(0,0,360,620),row=new Rect(0,100,360,246);
   AccessibilityNodeInfo marker=node(front,front.id,page==Page.INLINE?row:full);
   switch(page){
   case PLAYER:case INLINE:return node(front,null,full,marker);
   case CHAT_OVER_PLAYER:return node(front,null,full,marker,node(front,"direct_thread",row));
   case FOCUS_EDIT:AccessibilityNodeInfo edit=node(front,"fixture_editor",row);
     edit.setEditable(true);edit.setFocused(true);return node(front,null,full,marker,edit);
   case FOREIGN_MARKER:marker.setViewIdResourceName(App.IG.pkg+":id/"+App.IG.id);
     return node(front,null,full,marker);
   case UNKNOWN:return node(front,null,full,node(front,"unknown_fixture_player",full));
   default:return node(front,null,full,node(front,"ordinary_fixture_feed",full));
   }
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
   front=null;page=Page.FEED;info=new AccessibilityServiceInfo();
   info.eventTypes=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED|AccessibilityEvent.TYPE_WINDOWS_CHANGED;
   SelectiveJourneyQA.AREA=new Rect(0,0,360,620);
   f.ctl=Robolectric.buildActivity(Activity.class).setup().visible();f.idle();
   f.sc=Robolectric.buildService(GuardService.class).create();f.g=f.sc.get();f.store=FocusStore.Companion.get(f.g);
   int uid=14505;for(App x:App.values())install(x,uid++);
   f.store.getPrefs().edit().putLong("pause_until_wall",0).putBoolean("consented",true).putBoolean("protection_enabled",true).commit();
   f.store.clearRules();f.store.clearInterventions();
   shadowOf(f.g.getSystemService(PowerManager.class)).setIsInteractive(true);
   Method m=GuardService.class.getDeclaredMethod("onServiceConnected");m.setAccessible(true);m.invoke(f.g);
   assertEquals(Integer.parseInt(System.getProperty("social.qa.sdk")),Build.VERSION.SDK_INT);settle();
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
 void save(App app)throws Exception{
   press(f.text(a.getWindow().getDecorView(),"Add an app rule"));
   AlertDialog picker=ShadowAlertDialog.getLatestAlertDialog();assertTrue(picker.isShowing());
   Field jobs=MainActivity.class.getDeclaredField("workers");jobs.setAccessible(true);
   ((ExecutorService)jobs.get(a)).submit(()->{}).get(8,TimeUnit.SECONDS);settle();
   View pd=picker.getWindow().getDecorView();EditText search=find(pd,EditText.class,"Search selectable apps");assertNotNull(search);search.setText(app.pkg);settle();
   ListView list=find(pd,ListView.class,null);assertEquals("picker exposes this preinstalled fixture",1,list.getCount());
   assertTrue(list.performItemClick(list.getAdapter().getView(0,null,list),0,list.getItemIdAtPosition(0)));settle();
   AlertDialog editor=ShadowAlertDialog.getLatestAlertDialog();assertNotSame(picker,editor);assertTrue(editor.isShowing());
   Spinner choice=find(editor.getWindow().getDecorView(),Spinner.class,"Rule behavior");assertNotNull(choice);
   int index=-1;for(int i=0;i<choice.getCount();i++)if(app.choice.equals(choice.getItemAtPosition(i)))index=i;
   assertTrue("app-specific mode offered",index>=0);choice.setSelection(index);settle();assertEquals(app.choice,choice.getSelectedItem());
   press(editor.getButton(AlertDialog.BUTTON_POSITIVE));assertFalse(editor.isShowing());
   Rule r=f.store.rules().stream().filter(x->x.getPackageName().equals(app.pkg)).findFirst().get();
   assertTrue(r.getEnabled());assertEquals("CLIPS",r.getMode());assertEquals(app.label,r.getLabel());
 }
 void signal(App x,Page p,int type)throws Exception{
   front=x;page=p;AccessibilityEvent e=AccessibilityEvent.obtain(type);e.setPackageName(x.pkg);f.g.onAccessibilityEvent(e);
   f.idle();if(type!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)f.advance(210);settle();
 }
 void enter(App x,Page p)throws Exception{signal(x,p,AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);}
 void change(App x,Page p)throws Exception{signal(x,p,AccessibilityEvent.TYPE_VIEW_SELECTED);}
 View visible(App x)throws Exception{f.shown("Your short-video rule is on for "+x.label+".");f.shown(SelectiveJourneyQA.PAUSE);return f.panel();}
 void released(View old)throws Exception{f.absent();assertFalse("prior panel detached",old.isAttachedToWindow());}
 void journey(App x)throws Exception{
   save(x);enter(x,Page.FEED);f.absent();f.checkCount(0);change(x,Page.PLAYER);View first=visible(x);f.checkCount(1);
   change(x,Page.CHAT_OVER_PLAYER);released(first);change(x,Page.INLINE);f.absent();change(x,Page.UNKNOWN);f.absent();f.checkCount(1);
   change(x,Page.PLAYER);View second=visible(x);assertNotSame(first,second);
   change(x,Page.FOCUS_EDIT);released(second);change(x,Page.FEED);f.absent();f.checkCount(2);
   change(x,Page.PLAYER);View third=visible(x);f.tap(SelectiveJourneyQA.PAUSE);released(third);
   enter(x,Page.PLAYER);f.absent();f.checkCount(3);
 }
 @Test public void instagramPickerToViewerOrdinaryRecovery(){run(App.IG);}
 @Test public void facebookPickerToViewerOrdinaryRecovery(){run(App.FB);}
 @Test public void snapchatPickerToViewerOrdinaryRecovery(){run(App.SC);}
 void run(App x){try{journey(x);}catch(Exception e){throw new AssertionError(e);}}
 @Test public void separateRulesDoNotBorrowOtherAppsMarkerOrStalePause()throws Exception{
   save(App.IG);save(App.SC);enter(App.IG,Page.PLAYER);View old=visible(App.IG);View stale=f.text(old,SelectiveJourneyQA.PAUSE);
   enter(App.SC,Page.FOREIGN_MARKER);released(old);change(App.SC,Page.PLAYER);View current=visible(App.SC);
   assertTrue(stale.performClick());settle();assertSame(current,visible(App.SC));enter(App.FB,Page.PLAYER);released(current);f.checkCount(2);
 }
 @Test public void editorDisableOneRuleRetainsOtherAndOnlyRecordsVisiblePanels()throws Exception{
   save(App.IG);save(App.FB);enter(App.IG,Page.PLAYER);View old=visible(App.IG);enter(App.FB,Page.FEED);released(old);
   press(f.text(a.getWindow().getDecorView(),App.IG.label));AlertDialog editor=ShadowAlertDialog.getLatestAlertDialog();
   CheckBox enabled=(CheckBox)f.text(editor.getWindow().getDecorView(),"Rule enabled");assertTrue(editor.isShowing());assertTrue(enabled.isChecked());
   enabled.requestRectangleOnScreen(new Rect(0,0,Math.max(1,enabled.getWidth()),Math.max(1,enabled.getHeight())),true);
   settle();assertTrue("checkbox in shown editor",enabled.isShown());
   // CompoundButton toggles before superclass click dispatch; its listener-handled return is not a state oracle.
   enabled.performClick();settle();assertFalse("user unchecked only this rule",enabled.isChecked());
   press(editor.getButton(AlertDialog.BUTTON_POSITIVE));assertFalse(editor.isShowing());
   for(Rule r:f.store.rules())assertEquals(r.getPackageName().equals(App.FB.pkg),r.getEnabled());
   enter(App.IG,Page.PLAYER);f.absent();enter(App.FB,Page.UNKNOWN);f.absent();change(App.FB,Page.PLAYER);visible(App.FB);f.checkCount(2);
 }
}
