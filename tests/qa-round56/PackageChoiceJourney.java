import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.*; import android.content.*; import android.content.pm.*; import android.view.*; import android.widget.*;
import com.shaanguard.studyfocus.*; import com.shaanguard.studyfocus.Rule; import java.lang.reflect.Field; import java.util.concurrent.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*; import org.robolectric.shadows.ShadowAlertDialog;
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "en-rUS-w360dp-h640dp-port-mdpi", shadows={WindowReturnQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class PackageChoiceJourney {
 final WindowReturnQA f=new WindowReturnQA(); final String pkg="org.example.notebook", other="org.example.sketch";
 final Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
 ActivityController<MainActivity> ctl;MainActivity a; PackageManager pm; AlertDialog picker,editor; ListView list; EditText search;
 void idle() throws Exception { f.idle();f.flush();f.flush(); }
 void install(String p,int uid,String label)throws Exception{
   f.install(p,uid); ResolveInfo ri=new ResolveInfo();ri.activityInfo=new ActivityInfo();ri.activityInfo.packageName=p;ri.activityInfo.name=p+".Main";ri.activityInfo.applicationInfo=pm.getApplicationInfo(p,0);
   ri.nonLocalizedLabel=label;shadowOf(pm).addResolveInfoForIntent(launcher,ri);
 }
 void remove(String p)throws Exception{shadowOf(pm).removeResolveInfosForIntent(launcher,p);shadowOf(pm).removePackage(p);
  try{pm.getApplicationInfo(p,0);fail("fixture must remove app");}catch(PackageManager.NameNotFoundException expected){} }
 @Before public void begin()throws Exception{f.setup();f.store.clearRules();pm=f.svc.getPackageManager();install(pkg,16470,"Study Notebook");install(other,16471,"Study Sketch");
   ctl=Robolectric.buildActivity(MainActivity.class,new Intent(f.svc,MainActivity.class).putExtra("tab","rules")).setup().visible().windowFocusChanged(true);a=ctl.get();idle();
   assertEquals(System.getProperty("timer.qa.locale").substring(0,2),a.getResources().getConfiguration().getLocales().get(0).getLanguage());}
 @After public void end(){try{if(ctl!=null)ctl.pause().stop().destroy();}finally{f.end();}}
 <T extends View>T first(View v,Class<T> c){if(c.isInstance(v))return c.cast(v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){T t=first(g.getChildAt(i),c);if(t!=null)return t;}}return null;}
 void click(View v)throws Exception{assertNotNull(v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.performClick());idle();}
 void openPicker()throws Exception{click(f.find(a.getWindow().getDecorView(),"Add an app rule"));picker=ShadowAlertDialog.getLatestAlertDialog();assertTrue(picker.isShowing());
   Field jobs=MainActivity.class.getDeclaredField("workers");jobs.setAccessible(true);((ExecutorService)jobs.get(a)).submit(()->{}).get(10,TimeUnit.SECONDS);idle();View root=picker.getWindow().getDecorView();search=first(root,EditText.class);list=first(root,ListView.class);assertNotNull(list);assertNotNull(search);}
 View row(String s)throws Exception{search.setText(s);idle();assertEquals("one search match",1,list.getCount());return list.getAdapter().getView(0,null,list);}
 void pick(View v)throws Exception{list.performItemClick(v,0,0L); idle();}
 void openEditor(String target)throws Exception{openPicker();pick(row(target));editor=ShadowAlertDialog.getLatestAlertDialog();assertNotSame(picker,editor);assertTrue(editor.isShowing());assertNotNull(f.find(editor.getWindow().getDecorView(),target));}
 void save()throws Exception{click(editor.getButton(-1));}
 void expectRefusal()throws Exception{save();assertTrue("unavailable or changed package must not create a future rule",f.store.rules().isEmpty());assertTrue("keep draft available to cancel",editor.isShowing());assertNotNull("explain recovery on the actual editor",f.find(editor.getWindow().getDecorView(),"App changed or is unavailable. Cancel and choose it again."));click(editor.getButton(-2));assertFalse(editor.isShowing());}
 @Test public void removalBeforeNewRuleSaveStaysReversible()throws Exception{openEditor(pkg);remove(pkg);expectRefusal();openPicker();search.setText(pkg);idle();assertEquals(0,list.getCount());click(picker.getButton(-2));}
 @Test public void reinstallWithNewUidRequiresFreshSelection()throws Exception{openEditor(pkg);remove(pkg);install(pkg,16500,"Replacement Notebook");assertEquals(16500,pm.getApplicationInfo(pkg,0).uid);expectRefusal();openEditor(pkg);save();assertEquals(1,f.store.rules().size());assertEquals("Replacement Notebook",f.store.rules().get(0).getLabel());}
 @Test public void disabledPackageCannotReceiveNewRule()throws Exception{openEditor(pkg);pm.setApplicationEnabledSetting(pkg,PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED,pm.getApplicationEnabledSetting(pkg));expectRefusal();}
 @Test public void withdrawnPickerCannotStartAnotherDraft()throws Exception{openPicker();View old=row(pkg);click(picker.getButton(-2));pick(old);assertSame("a canceled app choice cannot reopen an editor",picker,ShadowAlertDialog.getLatestAlertDialog());assertTrue(f.store.rules().isEmpty());}
 @Test public void outOfDateResultRowCannotSelectDifferentPackage()throws Exception{openPicker();View old=row(pkg);View fresh=row(other);pick(old);assertTrue("old row cannot select a different app at its old index",picker.isShowing());pick(fresh);editor=ShadowAlertDialog.getLatestAlertDialog();assertNotSame(picker,editor);save();assertEquals(other,f.store.rules().get(0).getPackageName());}
 @Test public void ordinaryCurrentAppSavesOnceWithExpectedIdentity()throws Exception{openEditor(pkg);View save=editor.getButton(-1);click(save);click(save);assertEquals(1,f.store.rules().size());Rule r=f.store.rules().get(0);assertEquals(pkg,r.getPackageName());assertEquals("Study Notebook",r.getLabel());assertTrue(r.getEnabled());}
 @Test public void missingSavedTargetCanStillBeTurnedOffAndDeleted()throws Exception{openEditor(pkg);save();Rule original=f.store.rules().get(0);remove(pkg);click(f.find(a.getWindow().getDecorView(),"Study Notebook"));editor=ShadowAlertDialog.getLatestAlertDialog();CheckBox enabled=(CheckBox)f.find(editor.getWindow().getDecorView(),"Rule enabled");assertTrue(enabled.isChecked());enabled.performClick();idle();save();assertEquals(1,f.store.rules().size());assertEquals(original.getId(),f.store.rules().get(0).getId());assertFalse(f.store.rules().get(0).getEnabled());
  click(f.find(a.getWindow().getDecorView(),"Study Notebook · Off"));editor=ShadowAlertDialog.getLatestAlertDialog();click(editor.getButton(-3));AlertDialog conf=ShadowAlertDialog.getLatestAlertDialog();click(conf.getButton(-1));assertTrue(f.store.rules().isEmpty());}
}
