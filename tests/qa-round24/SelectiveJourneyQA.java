import android.accessibilityservice.*; import android.app.*; import android.content.*; import android.content.pm.*;
import android.graphics.Rect; import android.os.*; import android.view.*; import android.view.accessibility.*; import android.widget.*;
import com.shaanguard.studyfocus.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*;
import org.robolectric.android.controller.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;
import static org.junit.Assert.*; import static org.robolectric.Shadows.shadowOf;
import java.lang.reflect.*; import java.util.*; import java.util.concurrent.*;

/** No social app, live account, phone or system service grants. The connected accessibility binder
 * is represented only by fresh authored windows, active root and subscription metadata. The app,
 * WindowsManager, attached Views, prefs and SQLite use compiled code and the simulated framework. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={SelectiveJourneyQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class SelectiveJourneyQA {
 static final String Y="com.google.android.youtube", OTHER="org.example.otherfixture", GRACE="Let me reach search · 20s", PAUSE="Pause all protection for 5 min";
 static Rect AREA,TAB,FEED;
 enum Surface { NONE, HOME, SHORTS, WATCH, OWNER_DENY, OWNER_OK, SEARCH, BOTH, KEYBOARD, OTHER_APP }
 static Surface screen; static boolean subscribedAvailable; static AccessibilityServiceInfo info;
 @Implements(AccessibilityService.class) public static class Binder extends ShadowAccessibilityService {
  @Implementation protected AccessibilityServiceInfo getServiceInfo(){return subscribedAvailable?info:null;}
  @Implementation protected void setServiceInfo(AccessibilityServiceInfo next){info=next;}
  @Implementation protected AccessibilityNodeInfo getRootInActiveWindow(){return screen==Surface.NONE?null:root(screen);}
  @Override @Implementation protected List<AccessibilityWindowInfo> getWindows(){
   if(screen==Surface.NONE)return Collections.emptyList(); AccessibilityWindowInfo app=window(root(screen),41,AccessibilityWindowInfo.TYPE_APPLICATION);
   if(screen==Surface.KEYBOARD)return Arrays.asList(app,window(node("org.example.keyboard","keyboard",new Rect(0,400,360,620)),52,AccessibilityWindowInfo.TYPE_INPUT_METHOD));
   return Collections.singletonList(app);
  }
 }
 static AccessibilityNodeInfo node(String pkg,String id,Rect r,AccessibilityNodeInfo... kids){
  AccessibilityNodeInfo n=AccessibilityNodeInfo.obtain();n.setPackageName(pkg); if(id!=null)n.setViewIdResourceName(pkg+":id/"+id);n.setBoundsInScreen(r);n.setVisibleToUser(true);
  AccessibilityWindowInfo w=AccessibilityWindowInfo.obtain();shadowOf(w).setId(41);shadowOf(n).setAccessibilityWindowInfo(w);
  for(AccessibilityNodeInfo child:kids)shadowOf(n).addChild(child);return n;
 }
 static AccessibilityNodeInfo yt(String id,Rect r,AccessibilityNodeInfo... kids){return node(Y,id,r,kids);}
 static AccessibilityNodeInfo tab(String id){AccessibilityNodeInfo n=yt(id,TAB);n.setSelected(true);return n;}
 static AccessibilityNodeInfo feed(){AccessibilityNodeInfo n=yt("body_feed",FEED);n.setScrollable(true);return n;}
 static AccessibilityNodeInfo root(Surface s){
  switch(s){
   case HOME:return yt(null,AREA,tab("home_tab"),feed());
   case SHORTS:return yt(null,AREA,tab("shorts_tab"),yt("reel_watch_player",AREA));
   case WATCH:return yt(null,AREA,yt("watch_player",new Rect(0,0,360,270)));
   case OWNER_OK:case OWNER_DENY:{
    AccessibilityNodeInfo h=yt("channel_handle",new Rect(22,340,180,380));h.setText(s==Surface.OWNER_DENY?"@fixture":"@studyfixture");
    return yt(null,AREA,yt("watch_player",new Rect(0,0,360,270)),yt("video_owner",new Rect(5,290,340,405),h));
   }
   case SEARCH:case KEYBOARD: {AccessibilityNodeInfo n=yt("search_edit_text",new Rect(0,0,360,58));n.setEditable(true);n.setFocused(true);return yt(null,AREA,n);}
   case BOTH:return yt(null,AREA,tab("home_tab"),feed(),yt("reel_watch_player",AREA));
   default:return node(OTHER,null,AREA);
  }
 }
 static AccessibilityWindowInfo window(AccessibilityNodeInfo root,int id,int type){AccessibilityWindowInfo w=AccessibilityWindowInfo.obtain();
  ShadowAccessibilityWindowInfo sw=shadowOf(w);sw.setId(id);sw.setType(type);sw.setFocused(true);sw.setActive(true);sw.setBoundsInScreen(AREA);sw.setRoot(root);return w;}
 ActivityController<Activity> ctl;ServiceController<GuardService> sc; GuardService g; FocusStore store;long home1,home2,shorts;
 void idle(){shadowOf(Looper.getMainLooper()).idle();} void advance(long ms){shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms));}
 void flush()throws Exception{Field f=GuardService.class.getDeclaredField("worker");f.setAccessible(true);((ExecutorService)f.get(g)).submit(()->{}).get(8,TimeUnit.SECONDS);idle();}
 long add(String mode,String label){return store.saveRule(new com.shaanguard.studyfocus.Rule(0,Y,label,mode,30,10,0,0,127,true,false,""));}
 void emit(Surface s,int type){screen=s;AccessibilityEvent e=AccessibilityEvent.obtain(type);e.setPackageName(s==Surface.OTHER_APP?OTHER:Y);g.onAccessibilityEvent(e);idle();}
 void entry(Surface s){emit(s,AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);}
 void content(Surface s){emit(s,AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);advance(210);}
 @Before public void setup()throws Exception{
  AREA=new Rect(0,0,360,620);TAB=new Rect(10,540,78,600);FEED=new Rect(0,0,360,523);screen=Surface.NONE;subscribedAvailable=true;info=new AccessibilityServiceInfo();info.eventTypes=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED|AccessibilityEvent.TYPE_WINDOWS_CHANGED;
  ctl=Robolectric.buildActivity(Activity.class).setup().visible();idle();sc=Robolectric.buildService(GuardService.class).create();g=sc.get();store=FocusStore.Companion.get(g);
  assertEquals(System.getProperty("timer.qa.locale").substring(0,2),g.getResources().getConfiguration().getLocales().get(0).getLanguage());
  PackageInfo p=new PackageInfo();p.packageName=Y;p.applicationInfo=new ApplicationInfo();p.applicationInfo.packageName=Y;p.applicationInfo.enabled=true;p.applicationInfo.uid=14501;p.applicationInfo.flags|=ApplicationInfo.FLAG_SYSTEM;shadowOf(g.getPackageManager()).installPackage(p);
  store.getPrefs().edit().putLong("pause_until_wall",0).putBoolean("consented",true).putBoolean("protection_enabled",true).commit();store.clearRules();store.clearInterventions();
  home1=add("YT_HOME","YouTube Home");shorts=add("SHORTS","YouTube Shorts");home2=add("YT_HOME","Second Home schedule");
  shadowOf(g.getSystemService(PowerManager.class)).setIsInteractive(true);
  Method c=GuardService.class.getDeclaredMethod("onServiceConnected");c.setAccessible(true);c.invoke(g);flush();idle();
 }
 @After public void end(){if(sc!=null)sc.destroy();if(ctl!=null)ctl.pause().stop().destroy();}
 View panel()throws Exception{Field f=GuardService.class.getDeclaredField("view");f.setAccessible(true);return (View)f.get(g);}
 TextView text(View v,String title){if(v instanceof TextView&&title.contentEquals(((TextView)v).getText()))return (TextView)v;
  if(v instanceof ViewGroup){ViewGroup parent=(ViewGroup)v;for(int i=0;i<parent.getChildCount();i++){TextView z=text(parent.getChildAt(i),title);if(z!=null)return z;}}return null;}
 void absent()throws Exception{assertNull("no retained interruption over allowed surface",panel());}
 void shown(String t)throws Exception{View v=panel();assertNotNull("missing panel: "+t,v);assertTrue("not a drawn framework panel",v.isAttachedToWindow());assertTrue(v.isShown());assertNotNull("missing visible label: "+t,text(v,t));}
 void tap(String name)throws Exception{shown(name);TextView v=text(panel(),name);assertTrue(v.isShown());assertTrue(v.performClick());idle();}
 void homeGrace()throws Exception{entry(Surface.HOME);tap(GRACE);absent();}
 void checkCount(int n)throws Exception{flush();assertEquals(n,store.interventionCountToday());}
 @Test public void duplicateHomeRulesHonorOneTwentySecondGrace()throws Exception{homeGrace();advance(18000);entry(Surface.HOME);absent();checkCount(1);advance(2010);shown(GRACE);checkCount(2);}
 @Test public void shortsStillInterruptDuringHomeGrace()throws Exception{homeGrace();content(Surface.SHORTS);shown("Pause before the next Short.");assertNull(text(panel(),GRACE));checkCount(2);content(Surface.WATCH);absent();}
 @Test public void ordinaryWatchAndSearchStayOpenAfterGraceEnds()throws Exception{homeGrace();content(Surface.SEARCH);absent();advance(20010);absent();content(Surface.WATCH);absent();checkCount(1);}
 @Test public void conflictingFeedViewerIsNeverAnInterruption()throws Exception{entry(Surface.BOTH);absent();content(Surface.SHORTS);shown("Pause before the next Short.");content(Surface.BOTH);absent();checkCount(1);}
 @Test public void normalDepartureDoesNotGiveNextVisitAFreeHomePass()throws Exception{homeGrace();entry(Surface.OTHER_APP);absent();entry(Surface.HOME);shown(GRACE);checkCount(2);}
 @Test public void wholeAppRuleOutranksSelectiveHomeGrace()throws Exception{homeGrace();add("BLOCK","All of YouTube");flush();entry(Surface.WATCH);shown("All of YouTube is on your focus list. You are always in control.");assertNull(text(panel(),GRACE));checkCount(2);}
 @Test public void fiveMinutePauseFromShortsAllowsBothSurfaces()throws Exception{homeGrace();content(Surface.SHORTS);tap(PAUSE);absent();entry(Surface.HOME);absent();entry(Surface.SHORTS);absent();checkCount(2);}
 @Test public void keyboardMakesEvenWholeAppRuleReleaseTouch()throws Exception{add("BLOCK","All of YouTube");flush();entry(Surface.WATCH);shown(PAUSE);entry(Surface.KEYBOARD);absent();checkCount(1);}
 @Test public void unprovableSubscriptionLeavesSelectiveRulesOpen()throws Exception{subscribedAvailable=false;entry(Surface.SHORTS);absent();entry(Surface.HOME);absent();checkCount(0);}
 @Test public void disconnectDuringGraceDoesNotReviveInterruptedView()throws Exception{homeGrace();g.onInterrupt();screen=Surface.HOME;advance(20500);absent();checkCount(1);}

 @Test public void exactDeniedCreatorCanInterruptDuringHomeGraceButStudyOwnerCanPlay()throws Exception{
  store.saveRule(new com.shaanguard.studyfocus.Rule(0,Y,"Fictional creator","YT_DENY",30,10,0,0,127,true,false,"@fixture"));flush();
  homeGrace();content(Surface.OWNER_DENY);shown("Your YouTube creator rule is on.");content(Surface.OWNER_OK);absent();checkCount(2);
 }
 @Test public void powerSaverBurstUsesFinalCredibleSurfaceNotTransientShort()throws Exception{
  shadowOf(g.getSystemService(PowerManager.class)).setIsPowerSaveMode(true);entry(Surface.WATCH);absent();
  emit(Surface.SHORTS,AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);advance(220);absent();
  emit(Surface.WATCH,AccessibilityEvent.TYPE_VIEW_SELECTED);advance(250);absent();checkCount(0);
  emit(Surface.SHORTS,AccessibilityEvent.TYPE_VIEW_SELECTED);advance(460);shown("Pause before the next Short.");checkCount(1);
 }
 @Test public void disablingJustShortsInRulesEditorKeepsOtherHomeRuleAndSearchGrace()throws Exception{
  entry(Surface.SHORTS);shown("Pause before the next Short.");entry(Surface.OTHER_APP);absent();
  ActivityController<MainActivity> edit=Robolectric.buildActivity(MainActivity.class).setup().visible().windowFocusChanged(true);
  try{
   MainActivity a=edit.get();a.navigate("rules");idle();View row=text(a.getWindow().getDecorView(),"YouTube Shorts");assertNotNull("editor row",row);
   while(!row.isClickable())row=(View)row.getParent();row.performClick();idle();
   AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();CheckBox box=(CheckBox)text(d.getWindow().getDecorView(),"Rule enabled");assertNotNull(box);assertTrue(box.isChecked());
   box.performClick();assertFalse(box.isChecked());d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();idle();flush();
   assertFalse(store.rules().stream().filter(r->r.getId()==shorts).findFirst().get().getEnabled());
  }finally{edit.pause().stop().destroy();}
  entry(Surface.SHORTS);absent();entry(Surface.HOME);shown(GRACE);tap(GRACE);content(Surface.SEARCH);absent();checkCount(2);
 }
}
