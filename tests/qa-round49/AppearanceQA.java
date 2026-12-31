import android.app.*;import android.content.*;import android.os.*;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.android.controller.*;import org.robolectric.annotation.*;import org.robolectric.shadows.*;import static org.junit.Assert.*;import static org.robolectric.Shadows.shadowOf;
import java.util.*;
/** Native UI paths and saved preferences; framework Activity and dialogs simulated, not a device. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={SelectiveJourneyQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class AppearanceQA{
 final SelectiveJourneyQA f=new SelectiveJourneyQA(); final List<ActivityController<MainActivity>> hosts=new ArrayList<>(); final List<AlertDialog> ds=new ArrayList<>();
 @Before public void start()throws Exception{f.setup();f.store.getPrefs().edit().putString("theme_style","paper").putBoolean("dark",false).commit();assertEquals(Integer.parseInt(System.getProperty("access.qa.sdk")),Build.VERSION.SDK_INT);}
 @After public void end(){for(AlertDialog d:ds)if(d.isShowing())d.dismiss();Collections.reverse(hosts);for(ActivityController<MainActivity> a:hosts){if(!a.get().isDestroyed())a.pause().stop().destroy();}f.end();}
 ActivityController<MainActivity> screen(){ActivityController<MainActivity>a=Robolectric.buildActivity(MainActivity.class).setup().visible().windowFocusChanged(true);hosts.add(a);click(desc(a.get().getWindow().getDecorView(),"Open settings"));return a;}
 View desc(View v,String name){if(name.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=desc(g.getChildAt(i),name);if(x!=null)return x;}}return null;}
 void click(View v){assertNotNull("native control exists",v);assertTrue("attached",v.isAttachedToWindow());boolean handled=v.performClick();f.idle();assertTrue("control consumed the click or is a native CompoundButton",handled||v instanceof CompoundButton);}
 AlertDialog open(ActivityController<MainActivity>a){click(desc(a.get().getWindow().getDecorView(),"Choose a visual theme"));AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d.isShowing());ds.add(d);return d;}
 View row(AlertDialog d,String label){View v=desc(d.getWindow().getDecorView(),label);if(v==null)v=desc(d.getWindow().getDecorView(),label+", selected");assertNotNull(label,v);return v;}
 void mode(ActivityController<MainActivity>a){click(desc(a.get().getWindow().getDecorView(),"Midnight theme"));}
 void pick(ActivityController<MainActivity>a,String label){click(row(open(a),label));}
 void verify(String style,boolean dark){assertEquals("preserve independently selected skin",style,f.store.getPrefs().getString("theme_style",""));assertEquals("preserve independently selected mode",dark,f.store.getPrefs().getBoolean("dark",false));assertEquals(3,f.store.rules().size());assertTrue(f.store.getPrefs().getBoolean("protection_enabled",false));}
 void stop(ActivityController<MainActivity>a){a.windowFocusChanged(false).pause().stop();}
 void resume(ActivityController<MainActivity>a){a.restart().start().resume().visible().windowFocusChanged(true);f.idle();}
 void finish(ActivityController<MainActivity>a){a.windowFocusChanged(false).pause().stop().destroy();hosts.remove(a);}
 @Test public void freshModeAndSkinSurviveFreshActivity(){ActivityController<MainActivity>a=screen();mode(a);verify("paper",true);ActivityController<MainActivity>b=screen();pick(b,"Koi");verify("koi",true);ActivityController<MainActivity>c=screen();assertNotNull(f.text(c.get().getWindow().getDecorView(),"Koi"));assertTrue(((Switch)desc(c.get().getWindow().getDecorView(),"Midnight theme")).isChecked());}
 @Test public void cancelKeepsSavedSkinAndMode(){ActivityController<MainActivity>a=screen();AlertDialog d=open(a);click(d.getButton(-2));verify("paper",false);assertFalse(d.isShowing());}
 @Test public void sixSkinsCanBeExplicitlySelectedWithMidnightPreserved(){ActivityController<MainActivity>a=screen();mode(a);String[] names={"Little Orbit","Koi","Signal","After School","Pop Press","Paper Skies"},ids={"orbit","koi","signal","after","pop","paper"};for(int i=0;i<names.length;i++){ActivityController<MainActivity>b=screen();pick(b,names[i]);verify(ids[i],true);finish(b);}}
 @Test public void styleInOlderWindowMustKeepNewerMidnight(){ActivityController<MainActivity>a=screen();AlertDialog d=open(a);stop(a);ActivityController<MainActivity>b=screen();mode(b);verify("paper",true);finish(b);resume(a);click(row(d,"Koi"));verify("koi",true);}
 @Test public void modeInOlderWindowMustKeepNewerSkin(){ActivityController<MainActivity>a=screen();stop(a);ActivityController<MainActivity>b=screen();pick(b,"Signal");verify("signal",false);finish(b);resume(a);mode(a);verify("signal",true);}
 @Test public void explicitPickOfPreviouslySelectedStyleRestoresIt(){ActivityController<MainActivity>a=screen();AlertDialog d=open(a);stop(a);ActivityController<MainActivity>b=screen();pick(b,"Pop Press");verify("pop",false);finish(b);resume(a);click(row(d,"Paper Skies"));verify("paper",false);}
 @Test public void withdrawnPickerCannotWriteLateSelection(){ActivityController<MainActivity>a=screen();AlertDialog d=open(a);View v=row(d,"After School");d.cancel();f.idle();assertFalse(d.isShowing());assertTrue(v.performClick());f.idle();verify("paper",false);}
 @Test public void stoppedPickerCannotWritePendingClick(){ActivityController<MainActivity>a=screen();AlertDialog d=open(a);View v=row(d,"Koi");stop(a);assertTrue(v.performClick());f.idle();resume(a);verify("paper",false);}
}
