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

/** Text comes only from authored fixtures. Do not use real account identities or browsing data. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={CreatorStudyJourneyQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class CreatorStudyJourneyQA {
 static final String Y=SelectiveJourneyQA.Y, LABEL="Fixture video player";
 static final String ALLOW="YT_ALLOW", DENY="YT_DENY", CONSENT="Allow local comparison of the visible creator handle for this rule";
 static Rect AREA,PLAYER,ROW,FIELD;
 enum Page { AWAY, WATCH, TWO_OWNERS, FEED, TYPING, NO_OWNER, SETTINGS }
 static Page page;static String handle;static AccessibilityServiceInfo info;
 final WebRulesJourneyQA ui=new WebRulesJourneyQA();
 final SelectiveJourneyQA f=ui.f;
 ActivityController<MainActivity> ac;MainActivity a;
 static AccessibilityNodeInfo n(String id,Rect pos,AccessibilityNodeInfo...children){return SelectiveJourneyQA.yt(id,pos,children);}
 static AccessibilityNodeInfo owner(String name){
   AccessibilityNodeInfo t=n("channel_handle",FIELD);t.setText(name);return n("video_owner",ROW,t);
 }
 static String pkg(){return page==Page.SETTINGS?"com.android.settings":Y;}
 static AccessibilityNodeInfo tree(){
   switch(page){
   case AWAY:return null;
   case SETTINGS:return SelectiveJourneyQA.node(pkg(),null,AREA);
   case WATCH:return n(null,AREA,n("watch_player",PLAYER),owner(handle));
   case TWO_OWNERS:return n(null,AREA,n("watch_player",PLAYER),owner(handle),owner("@another_fixture"));
   case FEED:{AccessibilityNodeInfo tab=n("home_tab",new Rect(10,540,78,600));tab.setSelected(true);
     return n(null,AREA,tab,owner(handle));}
   case TYPING:{AccessibilityNodeInfo edit=n("search_edit_text",ROW);edit.setEditable(true);edit.setFocused(true);
     return n(null,AREA,n("watch_player",PLAYER),owner(handle),edit);}
   default:return n(null,AREA,n("watch_player",PLAYER));
   }
 }
 @Implements(AccessibilityService.class) public static class Binder extends ShadowAccessibilityService{
   @Implementation protected AccessibilityServiceInfo getServiceInfo(){return info;}
   @Implementation protected void setServiceInfo(AccessibilityServiceInfo value){info=value;}
   @Implementation protected AccessibilityNodeInfo getRootInActiveWindow(){return tree();}
   @Override @Implementation protected List<AccessibilityWindowInfo> getWindows(){
     return page==Page.AWAY?Collections.emptyList():Collections.singletonList(SelectiveJourneyQA.window(tree(),41,AccessibilityWindowInfo.TYPE_APPLICATION));
   }
 }
 void settle()throws Exception{ui.settle();}
 @Before public void setup()throws Exception{
   AREA=new Rect(0,0,360,620);PLAYER=new Rect(0,0,360,230);ROW=new Rect(10,270,350,350);FIELD=new Rect(25,280,280,325);
   page=Page.AWAY;handle="";info=new AccessibilityServiceInfo();info.eventTypes=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED|AccessibilityEvent.TYPE_WINDOWS_CHANGED;
   SelectiveJourneyQA.AREA=AREA;f.ctl=Robolectric.buildActivity(Activity.class).setup().visible();f.idle();
   f.sc=Robolectric.buildService(GuardService.class).create();f.g=f.sc.get();f.store=FocusStore.Companion.get(f.g);
   PackageManager pm=f.g.getPackageManager();PackageInfo p=new PackageInfo();p.packageName=Y;p.applicationInfo=new ApplicationInfo();
   p.applicationInfo.packageName=Y;p.applicationInfo.enabled=true;p.applicationInfo.uid=14501;p.applicationInfo.flags|=ApplicationInfo.FLAG_SYSTEM;p.applicationInfo.nonLocalizedLabel=LABEL;
   shadowOf(pm).installPackage(p);
   ResolveInfo ri=new ResolveInfo();ri.activityInfo=new ActivityInfo();ri.activityInfo.packageName=Y;ri.activityInfo.name=Y+".FixtureActivity";ri.activityInfo.applicationInfo=pm.getApplicationInfo(Y,0);ri.nonLocalizedLabel=LABEL;
   shadowOf(pm).addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),ri);
   f.store.getPrefs().edit().putLong("pause_until_wall",0).putBoolean("consented",true).putBoolean("protection_enabled",true).commit();
   f.store.clearRules();f.store.clearInterventions();shadowOf(f.g.getSystemService(PowerManager.class)).setIsInteractive(true);
   Method m=GuardService.class.getDeclaredMethod("onServiceConnected");m.setAccessible(true);m.invoke(f.g);settle();
   assertEquals(Integer.parseInt(System.getProperty("creator.qa.sdk")),Build.VERSION.SDK_INT);
   assertEquals(System.getProperty("timer.qa.locale").substring(0,2),f.g.getResources().getConfiguration().getLocales().get(0).getLanguage());
   ac=Robolectric.buildActivity(MainActivity.class,new Intent(f.g,MainActivity.class).putExtra("tab","rules")).setup().visible().windowFocusChanged(true);
   a=ac.get();settle();
 }
 @After public void end(){try{if(ac!=null)ac.pause().stop().destroy();}finally{f.end();}}
 View decor(AlertDialog d){return d.getWindow().getDecorView();}
 void press(View v)throws Exception{ui.press(v);}
 AlertDialog latest(){AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d.isShowing());return d;}
 AlertDialog draft(String mode,String names)throws Exception{
   press(f.text(a.getWindow().getDecorView(),"Add an app rule"));AlertDialog picker=latest();
   Field w=MainActivity.class.getDeclaredField("workers");w.setAccessible(true);((ExecutorService)w.get(a)).submit(()->{}).get(8,TimeUnit.SECONDS);settle();
   ui.find(decor(picker),EditText.class,"Search selectable apps").setText(Y);settle();
   ListView list=ui.find(decor(picker),ListView.class,null);assertEquals(1,list.getCount());assertTrue(list.performItemClick(list.getAdapter().getView(0,null,list),0,list.getItemIdAtPosition(0)));settle();
   AlertDialog d=latest();assertNotSame(picker,d);choose(d,mode);field(decor(d)).setText(names);settle();return d;
 }
 void choose(AlertDialog d,String mode)throws Exception{
   Spinner s=ui.find(decor(d),Spinner.class,"Rule behavior");String label=(ALLOW.equals(mode)?"Study creators only":"Block listed creators")+" · experimental";
   int i=0;while(i<s.getCount()&&!label.equals(s.getItemAtPosition(i)))i++;assertTrue(i<s.getCount());s.setSelection(i);settle();assertEquals(label,s.getSelectedItem());
 }
 EditText field(View v){if(v instanceof EditText && "@creator, @teacher".contentEquals(((EditText)v).getHint()==null?"":((EditText)v).getHint()))return(EditText)v;
   if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){EditText e=field(g.getChildAt(i));if(e!=null)return e;}}return null;}
 CheckBox consent(AlertDialog d){return(CheckBox)f.text(decor(d),CONSENT);}
 void apply(AlertDialog d)throws Exception{press(d.getButton(AlertDialog.BUTTON_POSITIVE));}
 void toggle(CheckBox c)throws Exception{assertTrue("visible checkbox",c.isShown());assertTrue(c.isEnabled());assertTrue(c.isAttachedToWindow());boolean old=c.isChecked();c.performClick();settle();assertNotEquals(old,c.isChecked());}
 void optIn(AlertDialog d)throws Exception{CheckBox c=consent(d);assertFalse(c.isChecked());toggle(c);assertTrue(c.isChecked());}
 void save(String mode,String names)throws Exception{
   AlertDialog d=draft(mode,names);optIn(d);apply(d);assertFalse(d.isShowing());
   assertTrue(f.store.rules().stream().anyMatch(x->x.getEnabled()&&Y.equals(x.getPackageName())&&mode.equals(x.getMode())&&names.equals(x.getTarget())));
 }
 void go(Page s,String name,boolean entry)throws Exception{
   page=s;handle=name;AccessibilityEvent e=AccessibilityEvent.obtain(entry?AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED:AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
   e.setPackageName(pkg());f.g.onAccessibilityEvent(e);f.idle();if(!entry)f.advance(230);settle();
 }
 void entry(String s)throws Exception{go(Page.WATCH,s,true);}
 void change(String s)throws Exception{go(Page.WATCH,s,false);}
 View blocked()throws Exception{f.shown("Your YouTube creator rule is on.");f.shown(SelectiveJourneyQA.PAUSE);return f.panel();}
 void release(View old)throws Exception{f.absent();assertFalse(old.isAttachedToWindow());}

 @Test public void noEditorConsentCannotActivateMatchingCreatorAndValidRetryCan()throws Exception{
   AlertDialog d=draft(DENY,"@fixture_film");apply(d);assertTrue(d.isShowing());assertNotNull(consent(d).getError());assertTrue(f.store.rules().isEmpty());
   press(d.getButton(AlertDialog.BUTTON_NEGATIVE));entry("@fixture_film");f.absent();f.checkCount(0);
   save(DENY,"@fixture_film");entry("@fixture_film");blocked();f.checkCount(1);
 }
 @Test public void twoStudyListsUnionAcrossScriptsButExplicitDenyOverridesOneName()throws Exception{
   save(ALLOW,"@Fixture_Maths");save(ALLOW,"@गणितशाला");save(DENY,"@FIXTURE_MATHS");
   entry("@गणितशाला");f.absent();change("@fixture_maths");View denied=blocked();
   change("@गणितशाला");release(denied);change("@unlisted_fixture");blocked();f.checkCount(2);
 }
 @Test public void canonicallyEquivalentHindiHandleMatchesWithoutTreatingDisplayNameAsAnOwner()throws Exception{
   String stored="@\u0958लमशाला", equivalent="@क\u093cलमशाला";assertFalse(stored.equals(equivalent));
   save(DENY,stored);entry(equivalent);View match=blocked();
   change("कलमशाला");release(match);change("@कलमशाला");f.absent();change("@क़लमशालाएक");f.absent();
   change(stored);blocked();f.checkCount(2);
 }
 @Test public void duplicateOwnerTypingAndMissingOwnerFailOpenThenRecognizedViewerRecovers()throws Exception{
   save(ALLOW,"@fixture_class");entry("@fixture_film");View first=blocked();
   go(Page.TWO_OWNERS,"@fixture_film",false);release(first);go(Page.NO_OWNER,"",false);f.absent();
   go(Page.TYPING,"@fixture_film",false);f.absent();go(Page.FEED,"@fixture_film",false);f.absent();
   change("@fixture_film");blocked();f.checkCount(2);
 }
 @Test public void changingCreatorPolicyInDraftNeedsFreshConsentAndDoesNotSaveOldIntent()throws Exception{
   AlertDialog d=draft(DENY,"@fixture_class");optIn(d);choose(d,ALLOW);assertFalse(consent(d).isChecked());apply(d);
   assertTrue(d.isShowing());assertTrue(f.store.rules().isEmpty());optIn(d);apply(d);assertFalse(d.isShowing());
   assertEquals(1,f.store.rules().size());assertEquals(ALLOW,f.store.rules().get(0).getMode());
   entry("@fixture_class");f.absent();change("@fixture_class_extra");blocked();f.checkCount(1);
 }
 @Test public void invalidMixedScriptEntryCannotSilentlyRestrictOtherCreators()throws Exception{
   String invalid="@mixकला";AlertDialog d=draft(ALLOW,invalid);optIn(d);apply(d);
   assertTrue(d.isShowing());assertNotNull(field(decor(d)).getError());assertTrue(f.store.rules().isEmpty());
   field(decor(d)).setText("@संगीत");apply(d);assertFalse(d.isShowing());
   entry(invalid);f.absent();change("@संगीत");f.absent();change("@fixture_film");blocked();f.checkCount(1);
 }
 @Test public void settingsStayOpenAndStudentCanTurnOffRuleWithoutReauthorizing()throws Exception{
   save(DENY,"@fixture_film");entry("@fixture_film");View first=blocked();
   go(Page.SETTINGS,"",true);release(first);press(f.text(a.getWindow().getDecorView(),LABEL));AlertDialog d=latest();
   assertFalse(consent(d).isChecked());CheckBox enabled=(CheckBox)f.text(decor(d),"Rule enabled");toggle(enabled);assertFalse(enabled.isChecked());apply(d);
   assertFalse(d.isShowing());Rule rule=f.store.rules().get(0);assertFalse(rule.getEnabled());assertEquals("@fixture_film",rule.getTarget());
   entry("@fixture_film");f.absent();change("@fixture_other");f.absent();f.checkCount(1);
 }
}
