import android.app.*;import android.appwidget.*;import android.content.*;import android.os.*;import android.service.quicksettings.*;import android.view.*;import android.widget.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.*;import org.robolectric.shadows.*;import com.shaanguard.studyfocus.*;import static org.junit.Assert.*;
/** Actual RemoteViews binding and tap or real tile handler; SystemUI and task delivery are modeled. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 30, qualifiers = "en-rUS-w360dp-h640dp-port-mdpi", shadows={ShortcutQA.SystemUI.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class ShortcutQA {
 @Implements(TileService.class) public static class SystemUI {
  static boolean locked; static Runnable deferred; static Intent routed; static boolean usedPending;
  @Implementation protected boolean isLocked(){return locked;}
  @Implementation protected void unlockAndRun(Runnable r){deferred=r;}
  @Implementation protected void startActivityAndCollapse(Intent i){usedPending=false;routed=new Intent(i);}
  @Implementation(minSdk=34) protected void startActivityAndCollapse(PendingIntent p){usedPending=true;assertTrue((Shadows.shadowOf(p).getFlags() & PendingIntent.FLAG_IMMUTABLE)!=0);routed=Shadows.shadowOf(p).getSavedIntent();}
 }
 SessionStore s=SessionStore.INSTANCE; Application app; ShadowAppWidgetManager mgr;ActivityController<MainActivity> ctl;MainActivity a; int wid;
 @Before public void setup(){app=RuntimeEnvironment.getApplication();mgr=Shadows.shadowOf(AppWidgetManager.getInstance(app)); SystemUI.locked=false;SystemUI.routed=null;SystemUI.deferred=null;SystemUI.usedPending=false;
 s.clearAll(app); FocusStore.Companion.get(app).getPrefs().edit().putString("draft_subject","StudyPrivate61").putBoolean("reflect",false).commit();
 assertEquals(System.getProperty("timer.qa.locale").substring(0,2),app.getResources().getConfiguration().getLocales().get(0).getLanguage());
 wid=mgr.createWidget(FocusWidgetProvider.class,R.layout.focus_widget);idle();}
 @After public void end(){if(ctl!=null)ctl.pause().stop().destroy();}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 View widget(){return mgr.getViewFor(wid);}
 Intent click(){View v=widget().findViewById(R.id.widget_open);assertTrue(v.performClick());idle();Intent i=Shadows.shadowOf(app).getNextStartedActivity();route(i);return i;}
 void route(Intent i){assertNotNull("actual routed intent",i);assertEquals(MainActivity.class.getName(),i.getComponent().getClassName());assertEquals(app.getPackageName(),i.getComponent().getPackageName());assertEquals("focus",i.getStringExtra("tab"));assertEquals(1,i.getExtras().size());assertNull(i.getData());}
 void open(Intent i){ctl=Robolectric.buildActivity(MainActivity.class,i).setup().windowFocusChanged(true);a=ctl.get();idle();}
 void warm(Intent i){ctl.newIntent(i);idle();}
 View txt(View v,String t){if(v instanceof TextView && t.contentEquals(((TextView)v).getText())) return v;if(v instanceof ViewGroup)for(int j=0;j<((ViewGroup)v).getChildCount();j++){View w=txt(((ViewGroup)v).getChildAt(j),t);if(w!=null)return w;}return null;}
 View label(String t){View v=txt(a.getWindow().getDecorView(),t);assertNotNull(t,v);return v;}
 void press(String t){View v=label(t);while(!v.isClickable())v=(View)v.getParent();v.performClick();idle();}
 void idleLedger(){assertNull(s.snapshot(app));assertEquals(0,s.entries(app,20,0).size());}
 void bareWidget(){assertEquals(app.getString(R.string.widget_title),((TextView)widget().findViewById(R.id.widget_title_text)).getText().toString());assertEquals(app.getString(R.string.widget_eyebrow),((TextView)widget().findViewById(R.id.widget_subtitle_text)).getText().toString());assertEquals(app.getString(R.string.widget_description),widget().findViewById(R.id.widget_open).getContentDescription().toString());}
 @Test public void coldWidgetNeedsExplicitStart(){bareWidget();open(click());label("Start 25 min");idleLedger();press("Start 25 min");assertNotNull(s.snapshot(app));label("Pause session");}
 @Test public void runningWarmWidgetIsIdempotent(){open(click());press("Start 25 min");String id=s.snapshot(a).getId();a.navigate("settings");idle();warm(click());warm(click());label("Pause session");assertEquals(id,s.snapshot(a).getId());assertFalse(s.snapshot(a).getPaused());assertTrue(s.entries(a,20,0).isEmpty());}
 @Test public void pausedWarmWidgetPreservesPause(){open(click());press("Start 25 min");press("Pause session");String id=s.snapshot(a).getId();a.navigate("rules");idle();warm(click());label("Resume session");assertEquals(id,s.snapshot(a).getId());assertTrue(s.snapshot(a).getPaused());}
 @Test public void darkThemedWidgetRemainsPrivate(){assertTrue(s.start(app,"Stopwatch","PrivateSubject61",25,5,1));FocusStore.Companion.get(app).getPrefs().edit().putString("theme_style","koi").putBoolean("dark",true).commit();
 new FocusWidgetProvider().onUpdate(app,AppWidgetManager.getInstance(app),new int[]{wid});idle();bareWidget();assertNull(txt(widget(),"PrivateSubject61"));open(click());label("Pause session");assertEquals("PrivateSubject61",s.snapshot(a).getSubject());}
 @Test public void twoWidgetHostsSurviveRecreation(){int other=mgr.createWidget(FocusWidgetProvider.class,R.layout.focus_widget);mgr.reconstructWidgetViewAsIfPhoneWasRotated(wid);open(click());wid=other;warm(click());label("Start 25 min");idleLedger();}
 @Test public void unlockedTileRoutesToIdleTimer(){FocusTileService tile=Robolectric.buildService(FocusTileService.class).create().get();tile.onClick();assertNull(SystemUI.deferred);route(SystemUI.routed);assertEquals(Build.VERSION.SDK_INT>=34,SystemUI.usedPending);open(SystemUI.routed);label("Start 25 min");idleLedger();}
 @Test public void lockedTileRequiresSystemCompletion(){FocusTileService tile=Robolectric.buildService(FocusTileService.class).create().get();SystemUI.locked=true;tile.onClick();assertNull(SystemUI.routed);assertNotNull(SystemUI.deferred);idleLedger();SystemUI.deferred=null;idle();assertNull(SystemUI.routed);
 tile.onClick();SystemUI.locked=false;SystemUI.deferred.run();route(SystemUI.routed);open(SystemUI.routed);label("Start 25 min");idleLedger();}
}
