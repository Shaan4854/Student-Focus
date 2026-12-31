import android.app.*;import android.content.Intent;import android.os.*;import android.view.*;import android.widget.*;import java.time.Duration;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;import org.robolectric.shadows.ShadowAlertDialog;import static org.junit.Assert.*;
/** Real Focus page and Android dialogs, persisted active session and native SQLite history.
 * Retained controls model queued callbacks; external navigation uses a platform-delivered intent. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class TimerDecisionQA {
 Application app; MainActivity a;ActivityController<MainActivity> ctl;SessionStore s=SessionStore.INSTANCE;FocusStore f;String id;
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 @Before public void setup(){app=RuntimeEnvironment.getApplication();ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();idle();
 assertEquals(System.getProperty("timer.qa.locale").substring(0,2),a.getResources().getConfiguration().getLocales().get(0).getLanguage());
 s.clearAll(app);f=FocusStore.Companion.get(app);f.getPrefs().edit().putBoolean("reflect",false).commit();
 assertTrue(s.start(app,"Stopwatch","Physics",25,5,1));id=s.snapshot(app).getId();a.navigate("focus");idle();}
 @After public void cleanup(){try{ctl.pause().stop().destroy();}catch(RuntimeException ignored){}}
 View find(View v,String t){if(v instanceof TextView && t.contentEquals(((TextView)v).getText()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=find(g.getChildAt(i),t);if(x!=null)return x;}}return null;}
 void press(String t){View v=find(a.getWindow().getDecorView(),t);assertNotNull("visible "+t,v);while(!v.isClickable())v=(View)v.getParent();tap(v);}
 void tap(View v){v.performClick();idle();}
 void reflect(){f.getPrefs().edit().putBoolean("reflect",true).commit();}
 AlertDialog open(boolean pause){press(pause?"Pause session":"End & save");AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);assertTrue(d.isShowing());return d;}
 void active(boolean paused){assertNotNull("same timer remains",s.snapshot(app));assertEquals(id,s.snapshot(app).getId());assertEquals(paused,s.snapshot(app).getPaused());assertNull("no premature receipt",s.entryById(app,id));}
 void saved(){assertNull(s.snapshot(app));assertEquals("Physics",s.entryById(app,id).getSubject());}
 @Test public void currentConfirmStillSaves(){tap(open(false).getButton(-1));saved();}
 @Test public void ordinaryPauseRemainsImmediate(){press("Pause session");active(true);press("Resume session");active(false);}
 @Test public void keepWinsOverQueuedEnd(){AlertDialog d=open(false);View keep=d.getButton(-2),end=d.getButton(-1);Handler h=new Handler(Looper.getMainLooper());h.post(()->keep.performClick());h.post(()->end.performClick());idle();active(false);}
 @Test public void cancelInvalidatesReflectedPause(){reflect();AlertDialog d=open(true);View now=d.getButton(-3);d.cancel();idle();tap(now);active(false);}
 @Test public void nativeSettingsNavigationWithdrawsEnd(){AlertDialog d=open(false);ctl.newIntent(new Intent(NotificationManager.ACTION_AUTOMATIC_ZEN_RULE));idle();assertNotNull("Settings destination",find(a.getWindow().getDecorView(),"Reset local data"));assertFalse("old timer prompt dismissed on native navigation",d.isShowing());active(false);}
 @Test public void oldEndCannotCommitAfterNativeNavigation(){AlertDialog d=open(false);View end=d.getButton(-1);ctl.newIntent(new Intent(NotificationManager.ACTION_AUTOMATIC_ZEN_RULE));idle();tap(end);active(false);}
 @Test public void backgroundWithdrawsStrictSave(){reflect();AlertDialog d=open(false);View now=d.getButton(-3);ctl.pause().stop();tap(now);ctl.restart().start().resume().visible();idle();active(false);}
 @Test public void replacementPromptHasIndependentConsent(){AlertDialog old=open(false);View previous=old.getButton(-1);tap(old.getButton(-2));AlertDialog fresh=open(false);tap(previous);active(false);assertTrue(fresh.isShowing());tap(fresh.getButton(-1));saved();}
 @Test public void freshReflectedPauseNowIsImmediate(){reflect();AlertDialog d=open(true);assertFalse(d.getButton(-1).isEnabled());assertEquals("Pause now",d.getButton(-3).getText().toString());tap(d.getButton(-3));active(true);}
 @Test public void freshReflectedSaveNowIsImmediate(){reflect();AlertDialog d=open(false);assertFalse(d.getButton(-1).isEnabled());assertEquals("Save now",d.getButton(-3).getText().toString());tap(d.getButton(-3));saved();}
 @Test public void reflectedWaitEndsOnlyOnConfirmation(){reflect();AlertDialog d=open(false);assertFalse(d.getButton(-1).isEnabled());Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11));assertTrue(d.getButton(-1).isEnabled());active(false);tap(d.getButton(-1));saved();}
 @Test public void replacementSessionNotChangedByEarlierPrompt(){AlertDialog d=open(false);String previous=id;s.end(app);assertTrue(s.start(app,"Stopwatch","Math",25,5,1));id=s.snapshot(app).getId();tap(d.getButton(-1));active(false);assertNotNull(s.entryById(app,previous));}
}
